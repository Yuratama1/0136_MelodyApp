T-15 Package 4 — Android Storage dan Playlist Cover
Status: PARTIAL
Implementasi
- Library menyediakan Android File Picker untuk memilih gambar cover playlist.
- Jika picker dibatalkan, data playlist tidak berubah.
- Cover JPEG, PNG, dan WebP divalidasi melalui signature, MIME bila tersedia, kemampuan decode, dan ukuran.
- File disalin secara terbatas ke Internal App Storage menggunakan nama/path yang dibuat aplikasi.
- playlists.cover_path diperbarui melalui Supabase PostgREST dengan bearer token aktif.
- Cover lama tidak dihapus otomatis.
- Jika path tersimpan tetapi file lokal tidak ditemukan, UI menampilkan keterangannya.
- Repository upload Admin mengirim raw bytes, bearer token, Content-Type, X-File-Name, dan X-Expected-Path sesuai source backend.
- UI Admin belum tersedia. Repository upload dapat diuji, tetapi alur Admin di aplikasi belum lengkap.
Batas cover 5 MiB merupakan keputusan implementasi Paket 4. FR-100 SRS tidak menetapkan batas ukuran khusus untuk playlist cover.
Verifikasi lokal
Perintah:
./gradlew :app:testDebugUnitTest :app:assembleDebug
Hasil yang dilaporkan Engineer: BUILD SUCCESSFUL, 120 test, 0 failure, 0 error, 0 skipped.

git diff --check juga dilaporkan lulus.

Test memakai MockWebServer lokal dan mencakup picker success/cancel, validasi serta penyalinan cover, persistensi path, refresh token setelah 401, header upload, konflik 409, dan koneksi terputus.

Hasil test di atas berasal dari laporan implementasi dan tidak dijalankan ulang saat dokumen ini ditulis.
Batas verifikasi
- Live upload belum diverifikasi.
- BitmapFactory, playback, dan upload belum diuji pada perangkat.
- UI Admin belum tersedia.
- Integrasi live ke Ktor dan Supabase belum diverifikasi.
Git
- Branch: feature/melody-full-implementation
- Source commit: 3a9808659e806da3aba2f1acce8dc858b314d6b4
- .DS_Store tetap untracked dan tidak distage.
- Tidak ada push, merge, atau deployment.
Kesimpulan
Paket 4 mengimplementasikan alur cover playlist lokal FR-100 dan komponen repository upload Admin yang dapat diuji. Paket tetap PARTIAL sampai UI Admin, pengujian perangkat, dan integrasi live yang diizinkan selesai.