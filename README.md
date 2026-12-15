# Buku Kerja

Buku catatan kerja untuk HP Android: daftar isi dengan bab dan sub bab, lalu satu halaman gulir per bab.

- **Unduh APK**: https://github.com/burhanclaude2314-art/buku-kerja/releases/latest/download/BukuKerja.apk
- Aplikasi bekerja tanpa internet. Catatan hanya tersimpan di HP; gunakan **Menu → Cadangkan semua buku** untuk menyimpan salinan.
- Butuh Android 8 atau lebih baru.

## Merilis update
1. Ubah `index.html` (atau isi `android/`).
2. Tulis ringkasan perubahan di `catatan-rilis.txt`; teks ini tampil di pemberitahuan update.
3. Commit dan push ke `main`. GitHub membuat APK dan rilis `v1.0.N` secara otomatis.
4. Aplikasi yang terpasang menampilkan pemberitahuan saat dibuka.

Butuh secret `KS_BASE64` (kunci .p12 dalam base64) dan `KS_PASS`. Kunci yang sama wajib dipakai terus.

`preview-hp.html` hanya untuk melihat aplikasi di komputer dalam bingkai HP.
