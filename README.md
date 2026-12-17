# Melody — Aplikasi Katalog dan Pemutar Musik

Melody adalah aplikasi mobile berbasis Android untuk mengelola koleksi dan memutar musik secara praktis. Aplikasi ini menyediakan katalog lagu, artis, album, genre, playlist, favorit, pencarian musik, serta fitur pemutaran audio.

Repository ini merupakan **Mobile Repository** yang digunakan untuk menyimpan kode sumber aplikasi Android Melody.

## Tujuan Proyek

1. Memudahkan pengguna menelusuri dan mencari katalog musik.
2. Menyediakan fitur untuk membuat dan mengelola playlist pribadi.
3. Memungkinkan pengguna menyimpan lagu ke daftar favorit dan melihat riwayat pemutaran.
4. Menyediakan pemutar musik dengan kontrol dasar dan antrean pemutaran.
5. Menyediakan hak akses berbeda untuk pengguna dan Admin dalam pengelolaan katalog musik.

## Ruang Lingkup Fitur

Fitur berikut merupakan ruang lingkup MVP yang telah disetujui dan akan dikembangkan secara bertahap. Daftar ini **bukan pernyataan bahwa seluruh fitur sudah tersedia**.

### Fitur Pengguna

- Registrasi, verifikasi email, login, pemulihan kata sandi, dan logout.
- Melihat katalog lagu, artis, album, dan genre.
- Mencari lagu, artis, dan album.
- Melihat detail lagu, artis, album, genre, dan playlist.
- Membuat, mengubah, dan menghapus playlist pribadi.
- Menambahkan atau menghapus lagu dari playlist.
- Mengelola daftar lagu favorit.
- Melihat riwayat pemutaran dan daftar lagu yang baru diputar.
- Memutar lagu dengan kontrol dasar, mini player, antrean, shuffle, dan repeat.
- Mengelola informasi profil pengguna.

### Fitur Admin

- Melihat ringkasan katalog musik.
- Menambah, melihat, mengubah, dan menghapus data lagu.
- Mengelola data artis.
- Mengelola data album.
- Mengelola data genre.

Hak akses Admin dan pengguna akan ditegakkan oleh backend, bukan hanya melalui tampilan aplikasi.

## Teknologi yang Digunakan

| Teknologi | Kegunaan |
|---|---|
| Kotlin | Bahasa pemrograman aplikasi |
| Jetpack Compose | Pembangunan antarmuka pengguna |
| Navigation Compose | Navigasi antarhalaman |
| MVVM | Pola arsitektur aplikasi |
| Repository Pattern | Pengelolaan akses dan sumber data |
| Supabase | Layanan backend utama |
| PostgreSQL | Basis data utama |
| Supabase Auth | Autentikasi dan pengelolaan sesi |
| Supabase REST API (PostgREST) | Komunikasi data melalui REST API |
| Retrofit | Klien komunikasi jaringan |
| Kotlin Serialization | Serialisasi dan parsing JSON |
| Hilt | Dependency injection |
| ViewModel dan StateFlow | Pengelolaan state antarmuka |
| Media3 ExoPlayer | Pemutaran file audio |
| Supabase Storage | Penyimpanan file audio dan gambar |
| Android Internal Storage | Penyimpanan lokal sampul playlist |

## Arsitektur Aplikasi

Melody menggunakan MVVM yang dipadukan dengan Repository Pattern. Batas tanggung jawab yang digunakan adalah:

- **UI Compose** menampilkan UI State dan meneruskan interaksi pengguna.
- **ViewModel** mengelola state dan logika presentasi untuk UI.
- **Repository** menjadi perantara antara ViewModel dan sumber data.
- **Remote Data Source** menangani komunikasi dengan layanan eksternal.

Alur akses data yang direncanakan:

```text
Antarmuka Jetpack Compose
          |
          v
       ViewModel
          |
          v
      Repository
          |
          v
  Remote Data Source
          |
          v
   Supabase REST API
          |
          v
      PostgreSQL
```

### Struktur Package

Struktur package aplikasi saat ini:

```text
app/src/main/java/com/example/melody/
├── app/
│   ├── MainActivity.kt
│   ├── MelodyApplication.kt
│   ├── navigation/
│   │   ├── MelodyNavHost.kt
│   │   └── MelodyRoute.kt
│   └── shell/
│       └── MelodyAppShell.kt
├── core/
│   ├── common/UiState.kt
│   ├── config/SupabaseConfig.kt
│   └── di/
│       ├── AuthRepositoryModule.kt
│       ├── NetworkModule.kt
│       └── SupabaseApiKeyInterceptor.kt
├── data/
│   ├── remote/auth/                 # Supabase Auth REST API dan DTO (T-06)
│   ├── repository/auth/            # Auth Repository (T-07/T-08/T-09)
│   └── session/                    # Session model, enkripsi, penyimpanan, restore/refresh (T-08)
└── feature/
    ├── auth/                       # Login, recovery/reset password, register, verifikasi (T-07/T-09)
    ├── home/HomeScreen.kt
    ├── library/LibraryScreen.kt
    ├── profile/ProfileScreen.kt
    └── search/SearchScreen.kt
```

Konvensi penempatan tanggung jawab untuk kode berikutnya:

| Package | Tanggung jawab |
|---|---|
| `app/` | Entry point aplikasi dan Activity. |
| `core/common/` | Tipe dan komponen umum yang benar-benar digunakan lintas bagian, termasuk shared UI State. |
| `core/di/` | Hilt Module dan komponen penyedia dependency aplikasi, termasuk client jaringan. |
| `core/config/` | Konfigurasi aplikasi yang divalidasi dan digunakan lintas komponen. |
| `core/model/` | Model yang memang digunakan bersama. Belum dibuat karena belum ada model lintas fitur. |
| `data/remote/` | Remote data source saat integrasi layanan dibuat. |
| `data/repository/` | Implementasi repository untuk sumber data. |
| `feature/<nama>/` | Komponen UI dan logic presentasi per fitur ketika task fitur disetujui. |

Package yang belum memiliki kode tidak dibuat sebagai placeholder. T-07 menambahkan registrasi dan verifikasi email. T-08 menambahkan login dan fondasi session persisten terenkripsi.

`UiState<T>` di `core/common/UiState.kt` menyediakan `Loading`, `Success(data)`, `Empty`, dan `Error(message, cause)`. `AuthViewModel` T-07 memakai state tersebut untuk mengelola operasi registrasi dan verifikasi email.

Dependency injection memakai Hilt. `MelodyApplication` tetap memakai `@HiltAndroidApp` dan `MainActivity` memakai `@AndroidEntryPoint`. Hilt Module ditempatkan di `core/di/` saat ada binding konkret yang perlu disediakan.

### Fondasi integrasi Supabase

Konfigurasi lokal Supabase dibaca dari `local.properties` dan disediakan ke aplikasi melalui `BuildConfig.SUPABASE_URL` serta `BuildConfig.SUPABASE_PUBLISHABLE_KEY`. File `local.properties` sudah diabaikan Git dan tidak boleh di-commit. Untuk menyiapkannya, salin `local.properties.example` menjadi `local.properties`, pertahankan `sdk.dir` yang sudah ada, lalu isi:

```properties
supabase.url=https://YOUR_PROJECT_REF.supabase.co
supabase.publishableKey=sb_publishable_YOUR_KEY
```

Build tetap berjalan jika kedua nilai tersebut belum tersedia; konfigurasi akan berstatus belum siap dan konfigurasi invalid menghasilkan pesan tanpa menampilkan key. Project URL harus menggunakan HTTPS. Gradle hanya menerima key dengan prefix Publishable Key `sb_publishable_` dan menolak key berprefix secret.

Publishable Key adalah key publik untuk client, bukan autentikasi pengguna. Jangan pernah memasukkan Supabase Secret Key atau Service Role Key ke aplikasi, `BuildConfig`, atau repository. Pembatasan akses data harus ditegakkan oleh PostgreSQL Row Level Security (RLS). OkHttp menambahkan Publishable Key melalui header `apikey`; belum ada JWT pengguna, endpoint tabel, atau request data produk pada fondasi ini.

Supabase Project URL dan Publishable Key belum dikonfigurasi pada checkout ini. Karena itu, koneksi backend belum diuji dan tidak diklaim berhasil.

Autentikasi menggunakan Supabase Auth. File audio katalog dan gambar katalog disimpan melalui Supabase Storage. Pencarian metadata musik publik dilakukan secara terpisah melalui MusicBrainz API dan tidak menggantikan basis data utama Melody.

## Penyimpanan dan Pemutaran Musik

- File audio katalog disimpan pada Supabase Storage.
- Gambar album dan artis disimpan pada Supabase Storage.
- Sampul playlist pengguna disimpan pada penyimpanan internal aplikasi di perangkat.
- Pemutaran audio menggunakan Media3 ExoPlayer.
- Fitur unduh musik untuk pemutaran offline dan pemutaran di latar belakang tidak termasuk ruang lingkup MVP.

## Repository Terkait

Backend dan dokumentasi API dikelola pada repository terpisah:

- [Melody API Repository](https://github.com/Yuratama1/0136_API_MelodyApp)

## Status Pengembangan

**Status saat ini: Fondasi proyek Android (T-02), arsitektur dasar (T-03), shell navigasi (T-04), fondasi Supabase (T-05/T-06), Register dan verifikasi email (T-07), Login dan session persistence (T-08), serta Forgot Password dan Reset Password (T-09) telah diimplementasikan untuk review.**

T-07 menyediakan registrasi dan verifikasi token email secara manual. T-08 menambahkan form login, validasi respons autentikasi, penyimpanan session terenkripsi dengan key AES-GCM yang dikelola Android Keystore, pemulihan session, dan refresh token. Data session disimpan sebagai ciphertext di `noBackupFilesDir`; token tidak dicatat melalui `toString()` DTO/model. T-09 menambahkan permintaan email pemulihan, verifikasi kode OTP bertipe `recovery`, dan penggantian password. Token recovery hanya dipakai sementara di memori untuk request update password dan tidak membentuk session login. T-10 menambahkan state awal pemulihan session, guard untuk empat route utama User, serta logout perangkat aktif dengan scope `local`; kegagalan konfirmasi server tetap mengakhiri session lokal, sedangkan kegagalan penghapusan lokal menutup route dan menyediakan retry cleanup. T-10-R1 menambahkan marker cleanup persisten yang diperiksa sebelum session dibaca serta invalidasi key Android Keystore sebagai fallback jika marker tidak dapat ditulis. Jika marker dan invalidasi key gagal bersamaan dengan penghapusan file, akses dikunci selama process aktif dan aplikasi menampilkan bahwa keamanan setelah restart belum dapat dipastikan. Sumber role Admin yang otoritatif belum tersedia sehingga role-based Admin routing menunggu T-11/T-13. T-10-R1 telah lulus 92 unit test dan Debug Build. URL dan Publishable Key Supabase tidak tersedia di checkout ini; login/logout live belum diverifikasi.

Pengembangan dilakukan secara bertahap berdasarkan daftar task dan kriteria penerimaan yang telah disetujui. Fitur hanya akan dinyatakan selesai setelah implementasi dan bukti pengujiannya ditinjau.

## Laporan Progres Mingguan

Laporan ini merangkum perjalanan pengembangan Melody berdasarkan riwayat repository, dokumentasi proyek, dan hasil pengujian yang tersedia sampai **17 Desember 2026**. Aktivitas yang belum memiliki bukti implementasi atau pengujian ditandai secara eksplisit dan tidak dianggap selesai.

### Minggu 1 — 22–28 November 2026
**Fokus: Inisiasi proyek, dokumentasi, fondasi Android, dan autentikasi awal.**

Aktivitas:
- Memulai proyek Melody dan menyiapkan Mobile Repository serta API Repository.
- Menyusun README awal untuk kedua repository dan panduan kerja AI Software Engineer melalui `AGENTS.md`.
- Menyusun baseline kebutuhan dan dokumen SRS awal sebagai acuan pengembangan.
- Menyiapkan fondasi Android menggunakan Kotlin dan Jetpack Compose.
- Menata package aplikasi, mendokumentasikan arsitektur MVVM + Repository Pattern, menambahkan model shared UI State, dan membuat shell navigasi User.
- Menyiapkan konfigurasi dan fondasi jaringan Supabase, kontrak Supabase Auth, dependency injection melalui Hilt, serta pengujian kontrak API.
- Mengimplementasikan registrasi dan verifikasi email (T-07), login dan penyimpanan session terenkripsi (T-08), serta alur forgot password dan reset password (T-09).
- Menambahkan pengujian untuk registrasi/verifikasi email dan pemulihan/reset password.

Hasil:
- Repository mobile dan API tersedia dengan dokumentasi awal.
- Fondasi aplikasi Android dan integrasi awal Supabase Auth tersedia.
- Alur registrasi, verifikasi email, login, dan pemulihan password telah diimplementasikan untuk ditinjau.
- Session disimpan secara terenkripsi; kredensial rahasia tidak boleh dimasukkan ke repository.

Bukti:
- Riwayat commit Mobile Repository pada 22–25 November 2026.
- Riwayat commit API Repository pada 24 November 2026.

### Minggu 2 — 29 November–5 Desember 2026
**Fokus: Penguatan session, logout, navigasi autentikasi, pengujian, dan penyelesaian dokumen SRS.**

Aktivitas:
- Mengimplementasikan logout lokal dan pembersihan session (T-10).
- Menambahkan authentication navigation guard untuk membatasi akses ke route utama User.
- Menambahkan mekanisme pemulihan pembersihan session yang tertunda (T-10-R1), termasuk marker cleanup persisten dan fallback invalidasi key Android Keystore.
- Memperbarui dokumentasi progres autentikasi.
- Melakukan validasi pada lingkungan Mac M3.
- Menyusun SRS Melody versi 0.1 menjadi dokumen 97 halaman, mencakup arsitektur, Use Case User/Admin, class diagram, dan 39 Activity Diagram. Requirement FR-001–105, NFR-01–13, dan AC-MVP-01–30 dipertahankan.

Hasil dan pengujian:
- T-10 dan T-10-R1 tercatat dalam riwayat implementasi Mobile Repository.
- Validasi yang dilaporkan pada 3 Desember menghasilkan **92/92 unit test lulus**, Debug Build berhasil, dan APK berhasil dibuat.
- SRS versi 0.1 tersedia sebagai dokumen untuk ditinjau; pengesahan akademik belum tercatat dan kolom tanda tangan masih kosong.

Batas verifikasi:
- Emulator smoke test belum terverifikasi.
- Koneksi Supabase live belum terverifikasi karena konfigurasi URL dan Publishable Key belum tersedia pada checkout yang diperiksa.
- Keberhasilan build dan unit test tidak dianggap sebagai bukti bahwa seluruh alur autentikasi live telah berhasil.

Bukti:
- Riwayat commit Mobile Repository pada 1–2 Desember 2026.
- Catatan validasi 3 Desember 2026 dan dokumentasi SRS 4 Desember 2026.

### Minggu 3 — 6–12 Desember 2026
**Fokus: Pemantauan dan pencatatan progres.**

Status berdasarkan bukti yang tersedia:
- Tidak ditemukan commit baru pada Mobile Repository maupun API Repository dalam periode ini.
- Belum ada bukti repository yang cukup untuk menyatakan adanya fitur baru yang telah diimplementasikan atau diuji pada minggu ini.

Catatan: keterangan ini hanya menunjukkan tidak adanya perubahan yang terverifikasi pada riwayat repository yang diperiksa; bukan kesimpulan bahwa tidak ada aktivitas di luar GitHub.

### Minggu 4 — 13–17 Desember 2026
**Fokus: Rekapitulasi progres dan pembaruan dokumentasi.**

Status:
- Sampai 17 Desember 2026, commit implementasi terbaru yang ditemukan pada Mobile Repository bertanggal 2 Desember 2026.
- API Repository belum menunjukkan commit implementasi backend setelah dokumentasi awal 24 November 2026.
- Laporan mingguan ini disiapkan untuk merangkum progres historis dan menjadi dasar pencatatan progres berikutnya.

Catatan: pembaruan README ini merupakan pembaruan dokumentasi. Pembaruan tersebut tidak berarti ada fitur aplikasi baru yang selesai pada minggu ini.

### Ringkasan Status Proyek

| Area | Status berdasarkan bukti yang tersedia |
|---|---|
| Inisiasi dan repository | Tersedia |
| Fondasi Android | Diimplementasikan |
| Navigasi dasar User | Diimplementasikan |
| Fondasi jaringan Supabase | Diimplementasikan; koneksi live belum diverifikasi |
| Registrasi dan verifikasi email | Diimplementasikan untuk review |
| Login dan session persistence | Diimplementasikan untuk review |
| Forgot Password dan Reset Password | Diimplementasikan untuk review |
| Logout dan navigation guard | Diimplementasikan untuk review |
| Pengujian unit | 92/92 lulus pada validasi 3 Desember 2026 |
| Emulator smoke test | Belum terverifikasi |
| Integrasi Supabase live | Belum terverifikasi |
| Katalog, playlist, favorit, riwayat, dan playback | Belum dinyatakan selesai berdasarkan bukti yang dicatat di atas |
| Pengesahan akademik SRS | Belum tercatat |

### Rencana Pencatatan Progres Berikutnya
- Melanjutkan task sesuai baseline requirement dan task breakdown yang telah disetujui.
- Mencatat setiap hasil implementasi berdasarkan commit, pengujian, dan bukti yang dapat diperiksa.
- Memperbarui laporan mingguan tanpa mengubah requirement atau menambahkan fitur di luar scope.
- Memverifikasi emulator dan koneksi Supabase live sebelum menyatakan integrasi terkait berhasil.

---

## Tahapan Pengembangan

Pengembangan Melody dibagi menjadi delapan fase:

1. Persiapan proyek dan fondasi aplikasi.
2. Autentikasi pengguna.
3. Katalog musik dan pengelolaan data Admin.
4. Katalog musik untuk pengguna.
5. Fitur musik personal: playlist, favorit, riwayat, dan profil.
6. Pemutaran musik dan antrean.
7. Integrasi penyimpanan file dan API publik.
8. Pengujian, keamanan, dokumentasi, dan persiapan demo.

## Pedoman Pengembangan

- Mengikuti requirement, keputusan, dan task proyek yang telah disetujui.
- Tidak menambahkan fitur di luar ruang lingkup tanpa persetujuan.
- Mengembangkan aplikasi secara bertahap dan mencatat perubahan melalui commit yang bermakna.
- Memperbarui dokumentasi progres mingguan berdasarkan pekerjaan yang benar-benar dilakukan.
- Tidak memasukkan kredensial rahasia atau kunci akses privat ke dalam repository.
- Memastikan README selalu mencerminkan kondisi implementasi yang sebenarnya.

---

**Pemilik proyek:** User  
**Nama proyek:** Melody  
**Platform:** Android  
**Repository:** Mobile Application
