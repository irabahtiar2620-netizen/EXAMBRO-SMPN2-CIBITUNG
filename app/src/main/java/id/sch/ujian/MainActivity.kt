package id.sch.ujian

import android.accounts.AccountManager
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.CountDownTimer
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

class MainActivity : Activity() {
    private lateinit var home: LinearLayout
    private lateinit var examBox: LinearLayout
    private lateinit var web: WebView
    private lateinit var lockView: LinearLayout
    private lateinit var lockTitle: TextView
    private lateinit var lockMsg: TextView
    private lateinit var lockInput: EditText
    private lateinit var timerView: TextView
    private lateinit var accountBtn: Button
    private val prefs by lazy { getSharedPreferences("ujian", android.content.Context.MODE_PRIVATE) }
    private val reqAccount = 101
    private var pass = ""
    private var email = ""
    private var running = false
    private var dialogOpen = false
    private var timeIsUp = false
    private var graceUntil = 0L
    private var viol = 0
    private var timer: CountDownTimer? = null
    private var afterPick: (() -> Unit)? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        // Blokir screenshot/rekam layar & jaga layar tetap menyala
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        email = prefs.getString("email", "") ?: ""

        val root = FrameLayout(this)

        home = column(Color.WHITE)
        home.addView(TextView(this).apply {
            text = "Ujian QR"; textSize = 28f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
        })
        home.addView(Button(this).apply { text = "Scan QR Soal"; setOnClickListener { scan() } })
        home.addView(Button(this).apply {
            text = "Masukkan link manual"
            setOnClickListener { manualLink("Ketik atau tempel link soal") }
        })
        accountBtn = Button(this)
        accountBtn.setOnClickListener { pickAccount { updateAccountBtn() } }
        home.addView(accountBtn)
        updateAccountBtn()

        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    val s = r.url.scheme ?: ""
                    if (s != "http" && s != "https") return true // blokir intent://, market:// dll
                    val asal = r.url.toString()
                    val baru = withEmail(asal)
                    if (baru != asal) {
                        v.loadUrl(baru)
                        return true
                    }
                    return false
                }
            }
        }

        timerView = TextView(this).apply {
            textSize = 16f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#EEEEEE")); setPadding(24, 16, 24, 16)
        }
        examBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            addView(timerView)
            addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(Button(this@MainActivity).apply {
                text = "Keluar (password pengawas)"; setOnClickListener { askExit() }
            })
        }

        lockView = column(Color.parseColor("#C62828")).apply { visibility = View.GONE; isClickable = true }
        lockTitle = TextView(this).apply {
            text = "Anda meninggalkan ujian!"; textSize = 24f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        }
        lockView.addView(lockTitle)
        lockMsg = TextView(this).apply { setTextColor(Color.WHITE); gravity = Gravity.CENTER }
        lockView.addView(lockMsg)
        lockInput = passField()
        lockInput.setTextColor(Color.BLACK); lockInput.setBackgroundColor(Color.WHITE)
        lockView.addView(lockInput, LinearLayout.LayoutParams(-1, -2))
        lockView.addView(Button(this).apply { text = "Buka kunci"; setOnClickListener { unlock() } })

        root.addView(home)
        root.addView(examBox)
        root.addView(lockView)
        setContentView(root)
    }

    private fun column(bg: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        setBackgroundColor(bg); setPadding(48, 48, 48, 48)
    }

    private fun passField() = EditText(this).apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        hint = "Password pengawas"
    }

    // ---------- Akun Google (dipilih dari akun yang sudah ada di HP) ----------

    private fun updateAccountBtn() {
        accountBtn.text = if (email.isEmpty()) "Pilih akun Google" else "Akun Google: $email (ganti)"
    }

    @Suppress("DEPRECATION")
    private fun pickAccount(then: () -> Unit) {
        afterPick = then
        try {
            val types = arrayOf("com.google")
            val i = if (android.os.Build.VERSION.SDK_INT >= 26)
                AccountManager.newChooseAccountIntent(null, null, types, null, null, null, null)
            else
                AccountManager.newChooseAccountIntent(null, null, types, false, null, null, null, null)
            startActivityForResult(i, reqAccount)
        } catch (e: Exception) {
            afterPick = null
            Toast.makeText(this, "Daftar akun Google tidak bisa dibuka", Toast.LENGTH_LONG).show()
            then()
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        super.onActivityResult(rc, res, data)
        if (rc == reqAccount) {
            val name = if (res == RESULT_OK) data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME) else null
            if (!name.isNullOrBlank()) {
                email = name
                prefs.edit().putString("email", name).apply()
            }
            val a = afterPick
            afterPick = null
            a?.invoke()
        }
    }

    private fun ensureEmail(go: () -> Unit) {
        if (email.isNotEmpty()) go() else pickAccount(go)
    }

    // Isi otomatis kolom email di Google Form (form harus memakai "Input responden")
    private fun withEmail(url: String): String {
        if (email.isEmpty()) return url
        return try {
            val u = Uri.parse(url)
            if (u.host == "docs.google.com" && (u.path ?: "").endsWith("/viewform") &&
                u.getQueryParameter("emailAddress") == null
            ) u.buildUpon().appendQueryParameter("emailAddress", email).build().toString()
            else url
        } catch (e: Exception) {
            url
        }
    }

    // ---------- Scan & pengaturan pengawas ----------

    private fun scan() {
        try {
            val opts = GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
            GmsBarcodeScanning.getClient(this, opts).startScan()
                .addOnSuccessListener { handleLink(it.rawValue ?: "") }
                .addOnFailureListener {
                    manualLink("Pemindai tidak tersedia (${it.message}). Masukkan link soal secara manual.")
                }
        } catch (e: Exception) {
            manualLink("Pemindai tidak tersedia. Masukkan link soal secara manual.")
        }
    }

    private fun handleLink(t: String) {
        if (t.startsWith("http", true)) askPassword(t.trim())
        else Toast.makeText(this, "QR ini bukan link soal", Toast.LENGTH_LONG).show()
    }

    private fun manualLink(msg: String) {
        val et = EditText(this).apply { hint = "https://..."; inputType = InputType.TYPE_TEXT_VARIATION_URI }
        AlertDialog.Builder(this)
            .setMessage(msg).setView(et)
            .setPositiveButton("Lanjut") { _, _ -> handleLink(et.text.toString().trim()) }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun askPassword(url: String) {
        val pw = passField()
        val mins = EditText(this).apply {
            hint = "Durasi ujian (menit), kosong = tanpa batas"
            inputType = InputType.TYPE_CLASS_NUMBER
            val saved = prefs.getInt("minutes", 0)
            if (saved > 0) setText(saved.toString())
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 16, 48, 0)
            addView(pw)
            addView(mins)
        }
        dialogOpen = true
        AlertDialog.Builder(this)
            .setTitle("Pengaturan pengawas")
            .setMessage(url).setView(box).setCancelable(false)
            .setPositiveButton("Mulai") { _, _ ->
                if (pw.text.isBlank()) {
                    Toast.makeText(this, "Password wajib diisi", Toast.LENGTH_SHORT).show()
                    home.postDelayed({ askPassword(url) }, 400)
                } else {
                    val m = mins.text.toString().trim().toIntOrNull() ?: 0
                    val p = pw.text.toString()
                    prefs.edit().putInt("minutes", m).apply()
                    ensureEmail { start(url, p, m) }
                }
            }
            .setNegativeButton("Batal", null)
            .setOnDismissListener { dialogOpen = false }
            .show()
    }

    // ---------- Ujian berjalan ----------

    private fun start(url: String, p: String, minutes: Int) {
        pass = p; viol = 0; timeIsUp = false
        home.visibility = View.GONE
        examBox.visibility = View.VISIBLE
        web.loadUrl(withEmail(url))
        graceUntil = SystemClock.elapsedRealtime() + 15000 // waktu untuk menyetujui dialog "sematkan layar"
        running = true
        try { startLockTask() } catch (_: Exception) {}
        immersive()
        startTimer(minutes)
    }

    private fun startTimer(minutes: Int) {
        timer?.cancel()
        if (minutes <= 0) {
            timerView.text = "Waktu: tanpa batas"
            return
        }
        timerView.text = "Sisa waktu: $minutes:00"
        timer = object : CountDownTimer(minutes * 60000L, 1000L) {
            override fun onTick(ms: Long) {
                val s = ms / 1000
                timerView.text = String.format("Sisa waktu: %02d:%02d", s / 60, s % 60)
            }

            override fun onFinish() {
                timeUp()
            }
        }.start()
    }

    private fun timeUp() {
        timeIsUp = true
        timerView.text = "Waktu habis"
        lockTitle.text = "Waktu ujian habis"
        lockMsg.text = "Serahkan HP ke pengawas."
        lockView.visibility = View.VISIBLE
    }

    private fun lock() {
        viol++
        lockTitle.text = "Anda meninggalkan ujian!"
        lockMsg.text = "Pelanggaran tercatat: ${viol}x\nSerahkan HP ke pengawas."
        lockView.visibility = View.VISIBLE
    }

    private fun unlock() {
        if (lockInput.text.toString() == pass) {
            lockInput.setText("")
            if (timeIsUp) {
                endExam()
                return
            }
            lockView.visibility = View.GONE
            try { startLockTask() } catch (_: Exception) {}
            graceUntil = SystemClock.elapsedRealtime() + 5000
            immersive()
        } else Toast.makeText(this, "Password salah", Toast.LENGTH_SHORT).show()
    }

    private fun endExam() {
        timer?.cancel()
        running = false
        try { stopLockTask() } catch (_: Exception) {}
        finish()
    }

    private fun askExit() {
        val et = passField(); dialogOpen = true
        AlertDialog.Builder(this)
            .setTitle("Keluar dari ujian").setView(et)
            .setPositiveButton("Keluar") { _, _ ->
                if (et.text.toString() == pass) endExam()
                else Toast.makeText(this, "Password salah", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .setOnDismissListener { dialogOpen = false }
            .show()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) { if (running) immersive(); return }
        if (running && !dialogOpen && lockView.visibility != View.VISIBLE &&
            SystemClock.elapsedRealtime() > graceUntil) lock()
    }

    override fun onDestroy() {
        timer?.cancel()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() { if (!running) super.onBackPressed() }

    @Suppress("DEPRECATION")
    private fun immersive() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }
}
