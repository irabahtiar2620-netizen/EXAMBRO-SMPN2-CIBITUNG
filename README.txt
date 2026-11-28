UJIAN QR - Aplikasi Android (WebView + kunci layar)

CARA MEMBUAT APK (tanpa Android Studio, lewat GitHub):
1. Buat akun di github.com, lalu buat repository baru (New repository).
2. Ekstrak zip ini di komputer. Buka repository > Add file > Upload files,
   lalu seret SEMUA isi folder UjianQR (termasuk folder .github dan app). Klik Commit.
   Jika folder .github tidak ikut terunggah: Add file > Create new file, ketik
   nama  .github/workflows/build.yml  lalu tempel isi file build.yml.
3. Buka tab Actions > Build APK > Run workflow. Tunggu sekitar 3-5 menit sampai hijau.
4. Buka hasil run tersebut, bagian Artifacts > UjianQR-apk (unduh zip, ekstrak, ambil app-debug.apk).
5. Kirim app-debug.apk ke HP siswa, izinkan "Instal dari sumber tidak dikenal", lalu instal.

CARA PAKAI:
- Pengawas membuka aplikasi > Scan QR Soal > isi password pengawas > Mulai.
- Layar disematkan (setujui dialog "Sematkan aplikasi" yang muncul), soal tampil layar penuh.
- Jika siswa meninggalkan aplikasi, layar terkunci merah; buka dengan password pengawas.
- Keluar hanya lewat tombol "Keluar" + password.
- Agar sematan layar butuh PIN untuk dilepas: Pengaturan > Keamanan > Sematkan aplikasi >
  aktifkan "Minta PIN sebelum melepas sematan".
