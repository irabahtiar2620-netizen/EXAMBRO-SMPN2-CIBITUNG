package id.sch.ujian

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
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
    private lateinit var lockMsg: TextView
    private lateinit var lockInput: EditText
    private var pass = ""
    private var running = false
    private var dialogOpen = false
    private var graceUntil = 0L
    private var viol = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        // Blokir screenshot/rekam layar & jaga layar tetap menyala
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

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

        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    val s = r.url.scheme ?: ""
                    return s != "http" && s != "https" // blokir intent://, market:// dll
                }
            }
        }
        examBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(Button(this@MainActivity).apply {
                text = "Keluar (password pengawas)"; setOnClickListener { askExit() }
            })
        }

        lockView = column(Color.parseColor("#C62828")).apply { visibility = View.GONE; isClickable = true }
        lockView.addView(TextView(this).apply {
            text = "Anda meninggalkan ujian!"; textSize = 24f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        })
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
        val et = passField(); dialogOpen = true
        AlertDialog.Builder(this)
            .setTitle("Pengawas: buat password ujian")
            .setMessage(url).setView(et).setCancelable(false)
            .setPositiveButton("Mulai") { _, _ ->
                if (et.text.isBlank()) {
                    Toast.makeText(this, "Password wajib diisi", Toast.LENGTH_SHORT).show()
                    home.postDelayed({ askPassword(url) }, 400)
                } else start(url, et.text.toString())
            }
            .setNegativeButton("Batal", null)
            .setOnDismissListener { dialogOpen = false }
            .show()
    }

    private fun start(url: String, p: String) {
        pass = p; viol = 0
        home.visibility = View.GONE
        examBox.visibility = View.VISIBLE
        web.loadUrl(url)
        graceUntil = SystemClock.elapsedRealtime() + 15000 // waktu untuk menyetujui dialog "sematkan layar"
        running = true
        try { startLockTask() } catch (_: Exception) {}
        immersive()
    }

    private fun lock() {
        viol++
        lockMsg.text = "Pelanggaran tercatat: ${viol}x\nSerahkan HP ke pengawas."
        lockView.visibility = View.VISIBLE
    }

    private fun unlock() {
        if (lockInput.text.toString() == pass) {
            lockInput.setText(""); lockView.visibility = View.GONE
            try { startLockTask() } catch (_: Exception) {}
            graceUntil = SystemClock.elapsedRealtime() + 5000
            immersive()
        } else Toast.makeText(this, "Password salah", Toast.LENGTH_SHORT).show()
    }

    private fun askExit() {
        val et = passField(); dialogOpen = true
        AlertDialog.Builder(this)
            .setTitle("Keluar dari ujian").setView(et)
            .setPositiveButton("Keluar") { _, _ ->
                if (et.text.toString() == pass) {
                    running = false
                    try { stopLockTask() } catch (_: Exception) {}
                    finish()
                } else Toast.makeText(this, "Password salah", Toast.LENGTH_SHORT).show()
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

    @Suppress("DEPRECATION")
    override fun onBackPressed() { if (!running) super.onBackPressed() }

    @Suppress("DEPRECATION")
    private fun immersive() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }
}
import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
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
    private lateinit var lockMsg: TextView
    private lateinit var lockInput: EditText
    private var pass = ""
    private var running = false
    private var dialogOpen = false
    private var graceUntil = 0L
    private var viol = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        // Blokir screenshot/rekam layar & jaga layar tetap menyala
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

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

        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    val s = r.url.scheme ?: ""
                    return s != "http" && s != "https" // blokir intent://, market:// dll
                }
            }
        }
        examBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(Button(this@MainActivity).apply {
                text = "Keluar (password pengawas)"; setOnClickListener { askExit() }
            })
        }

        lockView = column(Color.parseColor("#C62828")).apply { visibility = View.GONE; isClickable = true }
        lockView.addView(TextView(this).apply {
            text = "Anda meninggalkan ujian!"; textSize = 24f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        })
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
        val et = passField(); dialogOpen = true
        AlertDialog.Builder(this)
            .setTitle("Pengawas: buat password ujian")
            .setMessage(url).setView(et).setCancelable(false)
            .setPositiveButton("Mulai") { _, _ ->
                if (et.text.isBlank()) {
                    Toast.makeText(this, "Password wajib diisi", Toast.LENGTH_SHORT).show()
                    home.postDelayed({ askPassword(url) }, 400)
                } else start(url, et.text.toString())
            }
            .setNegativeButton("Batal", null)
            .setOnDismissListener { dialogOpen = false }
            .show()
    }

    private fun start(url: String, p: String) {
        pass = p; viol = 0
        home.visibility = View.GONE
        examBox.visibility = View.VISIBLE
        web.loadUrl(url)
        graceUntil = SystemClock.elapsedRealtime() + 15000 // waktu untuk menyetujui dialog "sematkan layar"
        running = true
        try { startLockTask() } catch (_: Exception) {}
        immersive()
    }

    private fun lock() {
        viol++
        lockMsg.text = "Pelanggaran tercatat: ${viol}x\nSerahkan HP ke pengawas."
        lockView.visibility = View.VISIBLE
    }

    private fun unlock() {
        if (lockInput.text.toString() == pass) {
            lockInput.setText(""); lockView.visibility = View.GONE
            try { startLockTask() } catch (_: Exception) {}
            graceUntil = SystemClock.elapsedRealtime() + 5000
            immersive()
        } else Toast.makeText(this, "Password salah", Toast.LENGTH_SHORT).show()
    }

    private fun askExit() {
        val et = passField(); dialogOpen = true
        AlertDialog.Builder(this)
            .setTitle("Keluar dari ujian").setView(et)
            .setPositiveButton("Keluar") { _, _ ->
                if (et.text.toString() == pass) {
                    running = false
                    try { stopLockTask() } catch (_: Exception) {}
                    finish()
                } else Toast.makeText(this, "Password salah", Toast.LENGTH_SHORT).show()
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

    @Suppress("DEPRECATION")
    override fun onBackPressed() { if (!running) super.onBackPressed() }

    @Suppress("DEPRECATION")
    private fun immersive() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }
}
import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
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
    private lateinit var lockMsg: TextView
    private lateinit var lockInput: EditText
    private var pass = ""
    private var running = false
    private var dialogOpen = false
    private var graceUntil = 0L
    private var viol = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        // Blokir screenshot/rekam layar & jaga layar tetap menyala
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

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

        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    val s = r.url.scheme ?: ""
                    return s != "http" && s != "https" // blokir intent://, market:// dll
                }
            }
        }
        examBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(Button(this@MainActivity).apply {
                text = "Keluar (password pengawas)"; setOnClickListener { askExit() }
            })
        }

        lockView = column(Color.parseColor("#C62828")).apply { visibility = View.GONE; isClickable = true }
        lockView.addView(TextView(this).apply {
            text = "Anda meninggalkan ujian!"; textSize = 24f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        })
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
        val et = passField(); dialogOpen = true
        AlertDialog.Builder(this)
            .setTitle("Pengawas: buat password ujian")
            .setMessage(url).setView(et).setCancelable(false)
            .setPositiveButton("Mulai") { _, _ ->
                if (et.text.isBlank()) {
                    Toast.makeText(this, "Password wajib diisi", Toast.LENGTH_SHORT).show()
                    home.postDelayed({ askPassword(url) }, 400)
                } else start(url, et.text.toString())
            }
            .setNegativeButton("Batal", null)
            .setOnDismissListener { dialogOpen = false }
            .show()
    }

    private fun start(url: String, p: String) {
        pass = p; viol = 0
        home.visibility = View.GONE
        examBox.visibility = View.VISIBLE
        web.loadUrl(url)
        graceUntil = SystemClock.elapsedRealtime() + 15000 // waktu untuk menyetujui dialog "sematkan layar"
        running = true
        try { startLockTask() } catch (_: Exception) {}
        immersive()
    }

    private fun lock() {
        viol++
        lockMsg.text = "Pelanggaran tercatat: ${viol}x\nSerahkan HP ke pengawas."
        lockView.visibility = View.VISIBLE
    }

    private fun unlock() {
        if (lockInput.text.toString() == pass) {
            lockInput.setText(""); lockView.visibility = View.GONE
            try { startLockTask() } catch (_: Exception) {}
            graceUntil = SystemClock.elapsedRealtime() + 5000
            immersive()
        } else Toast.makeText(this, "Password salah", Toast.LENGTH_SHORT).show()
    }

    private fun askExit() {
        val et = passField(); dialogOpen = true
        AlertDialog.Builder(this)
            .setTitle("Keluar dari ujian").setView(et)
            .setPositiveButton("Keluar") { _, _ ->
                if (et.text.toString() == pass) {
                    running = false
                    try { stopLockTask() } catch (_: Exception) {}
                    finish()
                } else Toast.makeText(this, "Password salah", Toast.LENGTH_SHORT).show()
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

    @Suppress("DEPRECATION")
    override fun onBackPressed() { if (!running) super.onBackPressed() }

    @Suppress("DEPRECATION")
    private fun immersive() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }
}
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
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
import com.google.zxing.integration.android.IntentIntegrator

class MainActivity : Activity() {
    private lateinit var home: LinearLayout
    private lateinit var examBox: LinearLayout
    private lateinit var web: WebView
    private lateinit var lockView: LinearLayout
    private lateinit var lockMsg: TextView
    private lateinit var lockInput: EditText
    private var pass = ""
    private var running = false
    private var dialogOpen = false
    private var graceUntil = 0L
    private var viol = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        // Blokir screenshot/rekam layar & jaga layar tetap menyala
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val root = FrameLayout(this)

        home = column(Color.WHITE)
        home.addView(TextView(this).apply {
            text = "Ujian QR"; textSize = 28f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
        })
        home.addView(Button(this).apply { text = "Scan QR Soal"; setOnClickListener { scan() } })

        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    val s = r.url.scheme ?: ""
                    return s != "http" && s != "https" // blokir intent://, market:// dll
                }
            }
        }
        examBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(Button(this@MainActivity).apply {
                text = "Keluar (password pengawas)"; setOnClickListener { askExit() }
            })
        }

        lockView = column(Color.parseColor("#C62828")).apply { visibility = View.GONE; isClickable = true }
        lockView.addView(TextView(this).apply {
            text = "Anda meninggalkan ujian!"; textSize = 24f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        })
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

    private fun scan() {
        IntentIntegrator(this)
            .setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
            .setPrompt("Arahkan kamera ke QR soal")
            .setBeepEnabled(false)
            .setOrientationLocked(false)
            .initiateScan()
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        val t = IntentIntegrator.parseActivityResult(rc, res, data)?.contents
        when {
            t == null -> super.onActivityResult(rc, res, data)
            t.startsWith("http", true) -> askPassword(t)
            else -> Toast.makeText(this, "QR ini bukan link soal", Toast.LENGTH_LONG).show()
        }
    }

    private fun askPassword(url: String) {
        val et = passField(); dialogOpen = true
        AlertDialog.Builder(this)
            .setTitle("Pengawas: buat password ujian")
            .setMessage(url).setView(et).setCancelable(false)
            .setPositiveButton("Mulai") { _, _ ->
                if (et.text.isBlank()) {
                    Toast.makeText(this, "Password wajib diisi", Toast.LENGTH_SHORT).show()
                    home.postDelayed({ askPassword(url) }, 400)
                } else start(url, et.text.toString())
            }
            .setNegativeButton("Batal", null)
            .setOnDismissListener { dialogOpen = false }
            .show()
    }

    private fun start(url: String, p: String) {
        pass = p; viol = 0
        home.visibility = View.GONE
        examBox.visibility = View.VISIBLE
        web.loadUrl(url)
        graceUntil = SystemClock.elapsedRealtime() + 15000 // waktu untuk menyetujui dialog "sematkan layar"
        running = true
        try { startLockTask() } catch (_: Exception) {}
        immersive()
    }

    private fun lock() {
        viol++
        lockMsg.text = "Pelanggaran tercatat: ${viol}x\nSerahkan HP ke pengawas."
        lockView.visibility = View.VISIBLE
    }

    private fun unlock() {
        if (lockInput.text.toString() == pass) {
            lockInput.setText(""); lockView.visibility = View.GONE
            try { startLockTask() } catch (_: Exception) {}
            graceUntil = SystemClock.elapsedRealtime() + 5000
            immersive()
        } else Toast.makeText(this, "Password salah", Toast.LENGTH_SHORT).show()
    }

    private fun askExit() {
        val et = passField(); dialogOpen = true
        AlertDialog.Builder(this)
            .setTitle("Keluar dari ujian").setView(et)
            .setPositiveButton("Keluar") { _, _ ->
                if (et.text.toString() == pass) {
                    running = false
                    try { stopLockTask() } catch (_: Exception) {}
                    finish()
                } else Toast.makeText(this, "Password salah", Toast.LENGTH_SHORT).show()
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

    @Suppress("DEPRECATION")
    override fun onBackPressed() { if (!running) super.onBackPressed() }

    @Suppress("DEPRECATION")
    private fun immersive() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }
}
