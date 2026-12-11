# AGENTS.md — SubsTrack API (Spring Boot)

Instruksi untuk AI coding agent. Baca file ini di awal setiap sesi.

## Tentang project

Backend untuk aplikasi mobile **SubsTrack** (repo `hafizadra/substrack`, Flutter): akun pengguna
(US-01) dan penyimpanan langganan di server untuk sinkronisasi. Tahap 2 tugas perorangan mata
kuliah Mobile App Development, Informatika Universitas Ciputra.

- Nama aplikasi yang tampil ke pengguna adalah **"SubsTrack"**. Pesan error API yang bisa tampil
  di aplikasi memakai bahasa Indonesia.
- Sumber kebenaran perilaku bisnis tetap di repo aplikasi: `docs/requirements.md` (US-xx, BR-xx),
  `docs/architecture.md`, dan `docs/roadmap.md` (Tahap 2: B.1 backend, B.2 login di Flutter,
  B.3 sinkronisasi). Repo ini tidak menyalin aturan itu; sebut nomornya.
- Server hanya berjalan lokal di MacBook (tanpa hosting). Penilaian lewat presentasi.
- Repo ini **publik**.

## Tahap saat ini

B.1 (backend). Urutan tugas:

| Tugas | Isi |
|---|---|
| B.1.1 | Kerangka proyek, MySQL lokal, health check, Swagger |
| B.1.2 | Flyway `V1__init.sql` (tabel, CHECK, FK, index) dan `V2__seed.sql` (kategori, katalog) |
| B.1.3 | Register: entity User, BCrypt, validasi, format error |
| B.1.4 | Login, pembuatan JWT, resource server, `GET /auth/me` |
| B.1.5 | `GET /categories`, `GET /catalog-services` |
| B.1.6 | Langganan: baca daftar dan satu item, isolasi pemilik |
| B.1.7 | Langganan: buat, semua validasi, `clientRef` aman diulang |
| B.1.8 | Langganan: ubah (dengan `version`) dan hapus |
| B.1.9 | Siap demo: README endpoint + contoh `curl`, Swagger, akses dari iPhone lewat IP Mac |

P.1 (US-17 Profil): P.1.1 dan P.1.2 **selesai** (11 Des 2026).
Keputusan dan kontrak ada di repo aplikasi (`docs/architecture.md` 7.5, `docs/roadmap.md`
P.1); ringkasan di README bagian "P.1: profil".

| Tugas | Isi |
|---|---|
| P.1.1 (selesai) | Migrasi V3 (`display_name`, `password_changed_at`, CHECK), `UserResponse.displayName`, `CurrentUser` menolak `iat < password_changed_at`, `GET /auth/me` lewat `CurrentUser`. Wajib `mysqldump` database `substrack` ke `~/Documents/project/_review/substrack_sebelum_v3.sql` sebelum backend V3 pertama kali dijalankan pada database itu |
| P.1.2 (selesai) | `PATCH /auth/me`, `PUT /auth/me/email`, `PUT /auth/me/password` + test + Swagger + README |

## Teknologi (sudah final)

- Java 21, Spring Boot 4.2.0, Maven Wrapper (`./mvnw`)
- MySQL 9.5 lokal (Homebrew); skema hanya lewat Flyway, Hibernate `ddl-auto=validate`
- Spring Security + OAuth2 Resource Server (JWT HS256 lewat Nimbus), BCrypt
- springdoc-openapi 3.2.1 (Swagger UI)
- Test: starter test Spring Boot 4 per modul, MockMvc, database MySQL lokal `substrack_test`
  (tanpa Docker/Testcontainers, tanpa H2)
- **Jangan menambah, mengganti, atau meng-upgrade dependensi tanpa persetujuan saya.**

## Aturan arsitektur

- Paket per fitur di `com.hafizadra.substrack.api`: `auth`, `user`, `subscription`, `category`,
  `catalog`, `common` (format error, handler global), `config` (security, JWT).
- Alur satu arah: Controller → Service → Repository (Spring Data JPA). Controller tidak
  memanggil repository. Service memegang aturan bisnis dan transaksi.
- DTO request/response memakai `record` Java, terpisah dari entity. Entity tidak pernah
  dikirim langsung sebagai JSON. Tanpa Lombok.
- Langganan selalu dibatasi pemiliknya. Data milik pengguna lain dijawab **404**, bukan 403.

## Aturan data yang tidak boleh dilanggar

- Uang = `int` rupiah di Java, `INT` di MySQL, integer di JSON. Jangan pernah `double`,
  `float`, atau `BigDecimal` untuk uang.
- Tanggal tagihan dan trial = `LocalDate` di Java, `DATE` di MySQL, `"YYYY-MM-DD"` di JSON.
  `createdAt`/`updatedAt` = `Instant`, `DATETIME(3)` UTC.
- Zona waktu dikunci UTC: `connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true` di
  URL JDBC dan `hibernate.jdbc.time_zone=UTC`. Wajib ada test bahwa DATE `"2026-12-12"` dibaca
  kembali persis `"2026-12-12"`.
- Enum ditulis huruf besar di database dan JSON: status `TRIAL`, `ACTIVE`, `PAUSED`,
  `CANCELLED`, `EXPIRED`; siklus `WEEKLY`, `MONTHLY`, `QUARTERLY`, `YEARLY`.
- ID kategori dan katalog di seed **sama** dengan seed Drift di aplikasi.
- Aturan sederhana ditegakkan dua kali: di Service (pesan yang jelas) **dan** sebagai CHECK di
  tabel. Untuk `subscriptions`, selain padanan CHECK di Drift (`lib/data/database/tables.dart`):
  YEARLY wajib `billing_month`, pengingat 7 hari ditolak untuk WEEKLY (BR-04), dan TRIAL berarti
  `price_idr = price_after_trial_idr` (BR-06). Jangan memakai kolom yang punya aksi FK
  (`user_id`, `category_id`, `catalog_service_id`) di dalam CHECK, karena MySQL melarangnya.
  Setiap CHECK punya test INSERT yang melanggarnya.
- Rentang tanggal BR-13 tidak dicek di server (bergantung pada "hari ini" di HP).
- Hapus langganan = hapus permanen.

## Auth dan API

- Prefix `/api/v1`. JSON camelCase. Error memakai ProblemDetail (RFC 9457) ditambah `code` dan
  `errors` per kolom, pesan bahasa Indonesia.
- Register: email + password saja. Email disimpan huruf kecil dan di-trim; email ganda →
  409 "Email sudah digunakan". Password minimal 8 dan maksimal 64 karakter, **dan** paling
  banyak 72 byte UTF-8 (batas BCrypt); pesan bahasa Indonesia, bukan error 500.
- Login salah → 401 "Email atau password salah" (tidak menyebut bagian mana yang salah).
- JWT HS256, rahasia dari `SUBSTRACK_JWT_SECRET`; klaim `sub` (id pengguna), `role`, `iss`
  (`substrack-api`), `iat`, `exp`. Berlaku 7 hari, tanpa refresh token. Stateless.
- Publik tanpa token: `/auth/register`, `/auth/login`, `/categories`, `/catalog-services`,
  `/actuator/health`, Swagger. Selain itu wajib token.
- Keputusan B.1.4:
  - Semua 401 karena token (tanpa token, rusak, kunci lain, kedaluwarsa, `alg` lain, pengguna
    sudah tidak ada) memakai satu pesan: `UNAUTHORIZED` "Sesi tidak valid atau sudah berakhir.
    Silakan masuk kembali." Klien tidak diberi tahu bagian token mana yang salah.
  - Login selalu menjalankan BCrypt tepat sekali: email tidak terdaftar dibandingkan dengan
    hash dummy, password > 72 byte diganti nilai acak. Respons dan waktunya setara dengan
    password salah (`INVALID_CREDENTIALS`).
  - Header `Authorization` diabaikan di `POST /auth/register` dan `POST /auth/login`, supaya
    token lama di aplikasi tidak menghalangi login ulang.
  - Body 401 hanya ditulis oleh `GlobalExceptionHandler` (handler `UnauthorizedException`,
    termasuk header `WWW-Authenticate: Bearer`); entry point Spring Security meneruskan ke
    sana lewat `HandlerExceptionResolver`. Jangan menulis JSON 401 di tempat lain.
  - Kunci JWT = byte UTF-8 `SUBSTRACK_JWT_SECRET` apa adanya, minimal 32 byte; lebih pendek
    → aplikasi gagal start.
- Keputusan B.1.5:
  - `GET /categories` dan `GET /catalog-services` publik hanya untuk GET; metode lain ke
    alamat itu tetap wajib token. Header `Authorization` diabaikan di kedua GET itu (sama
    seperti register/login), jadi token rusak atau kedaluwarsa tidak membuatnya 401.
  - Respons berupa array JSON biasa tanpa paginasi, urut `id` naik (sama dengan
    `LocalCategoryRepository` di aplikasi; urutan seed katalog sudah per kategori).
  - Katalog memakai kunci `isActive` (sama dengan kolom Drift); kolom null tetap dikirim.
  - Filter `?active=`: bawaan `true` (hanya aktif, untuk pemilih layanan US-03), `false` =
    hanya nonaktif. Belum ada opsi "semua"; ditambah di B.3 bila dibutuhkan. Nilai selain
    true/false → 400 `VALIDATION` dengan `errors.active`.
  - Kedua entity `@Immutable` (hanya dibaca); `categoryId` dipetakan sebagai angka, bukan
    relasi `@ManyToOne`.
- Keputusan B.1.6:
  - Semua endpoint langganan (B.1.6–B.1.8) mengambil id pengguna lewat komponen
    `auth.CurrentUser`, bukan langsung dari `jwt.getSubject()`. Komponen ini memastikan
    pengguna masih ada (`existsById`) dan melempar `UnauthorizedException` bila tidak, atau
    bila `sub` bukan angka. Jadi token akun yang sudah dihapus → 401, bukan daftar kosong,
    404, atau 500 karena foreign key saat POST. `SecurityConfig` tidak diubah.
  - Daftar langganan urut `nextPaymentDate` naik lalu `id` naik (sama dengan
    `LocalSubscriptionRepository` di aplikasi), array biasa tanpa paginasi.
  - Satu item dicari dengan `findByIdAndUserId` (satu query). Tidak ada dan milik orang lain
    dijawab sama persis: 404 `SUBSCRIPTION_NOT_FOUND` "Langganan tidak ditemukan."
  - JSON memakai nama kolom Drift (termasuk `isConverted`), kunci null tetap dikirim, dan
    `userId` tidak pernah dikirim. `user_id` dipetakan sebagai angka, bukan relasi.
- Keputusan B.1.8:
  - PUT membawa body lengkap (kolom yang tidak dikirim = null) ditambah `version` wajib
    (≥ 0). `id`, `clientRef`, `userId`, `createdAt`, `updatedAt` di body diabaikan, supaya
    objek hasil GET bisa dikirim balik apa adanya. Aturan sama persis dengan POST lewat
    interface `DataLangganan` dan `SubscriptionRules.periksa`; test refleksi memastikan
    anotasi kedua record request tetap sama.
  - Dua lapis version. Lapis 1: version kiriman klien dibandingkan dengan version entity
    yang dimuat, karena `@Version` Hibernate hanya membandingkan dengan nilai dari database
    dan mengabaikan kiriman klien. Lapis 2: `@Version` (`UPDATE … WHERE version = ?`)
    menangkap PUT atau DELETE lain di antara SELECT dan UPDATE; service memanggil
    `flush()` di dalam `try` lalu menerjemahkan `ObjectOptimisticLockingFailureException`.
    Keduanya → 409 `SUBSCRIPTION_CONFLICT` "Langganan ini sudah diubah sejak terakhir
    dimuat. Muat ulang lalu coba lagi."
  - Version dibandingkan sebagai `long` primitif, tidak pernah `!=` pada dua `Long` (cache
    `Long` hanya −128..127). Ada test dengan version 200.
  - PUT tanpa perubahan isi → 200, `version` dan `updatedAt` tidak naik (Hibernate tidak
    menjalankan UPDATE). `version` berarti "data berubah".
  - Urutan PUT: 401 (token/CurrentUser) → 400 (`@Valid`, aturan, kategori/katalog) → 404
    (`findByIdAndUserId`) → 409. 404 sebelum 409 supaya version milik orang lain tidak
    terungkap.
  - DELETE tanpa `version` (hapus selalu menang), 204 tanpa body. Tidak ada, sudah dihapus,
    atau milik orang lain → 404 yang sama, termasuk DELETE kedua kali (hapus permanen tanpa
    jejak). Di B.3, 404 pada DELETE dianggap berhasil oleh aplikasi.
- `POST /subscriptions` dengan `clientRef` yang sudah ada mengembalikan data lama (aman
  diulang). `PUT` membawa `version`; `version` lama → 409.
- `clientRef` boleh tidak dikirim (B.1.7): server lalu membuat UUID sendiri sebelum
  menyimpan, karena kolom `client_ref` NOT NULL. Ini supaya demo lewat Swagger/curl tidak
  perlu mengetik UUID. Idempotensi hanya berlaku bila `clientRef` dikirim klien.
- Keputusan P.1.1 (US-17; architecture 7.5.1 dan 7.5.4 repo aplikasi):
  - V3 menambah `users.display_name` dan `users.password_changed_at`, keduanya nullable dan
    **tidak diisi untuk baris lama**. `password_changed_at` NULL = password belum pernah
    diganti = semua token akun itu tetap sah (melindungi akun demo). Jangan pernah mengisi
    kolom ini untuk baris lama.
  - `UserResponse` membawa `displayName` (kunci tetap dikirim walau null) di register,
    `login.user`, dan `GET /auth/me`. `passwordChangedAt` tidak pernah dikirim.
  - `CurrentUser` menolak token bila `password_changed_at` tidak null dan
    `iat < password_changed_at` yang **dipotong ke detik** (K1, karena `iat` berketelitian
    detik). Token baru dari ganti password (P.1.2) harus memakai `iat` = waktu penggantian.
    Batasan: token lain yang terbit di detik yang sama tepat sebelum penggantian masih lolos.
  - K2: password pernah diganti dan token tanpa `iat` → 401. **Batasan yang diketahui:** bila
    token tidak punya `iat` tetapi punya `exp`, Spring Security (`MappedJwtClaimSetConverter`)
    mengisi `iat = exp − 1 detik`, jadi token itu lolos; K2 hanya berlaku untuk token tanpa
    `iat` dan tanpa `exp`. Token seperti itu hanya bisa dibuat bila kunci JWT bocor, dan
    pemegang kunci bisa memalsukan `iat` apa pun juga. `JwtConfig` sengaja tidak diubah.
  - `CurrentUser` membaca database lewat `UserRepository.findStatusPasswordById` (JPQL yang
    hanya memilih `passwordChangedAt`, hasil record `user.StatusPassword`), **bukan
    `findById`**. `findById` bisa mengembalikan entity dari cache persistence context
    walaupun barisnya sudah dihapus atau diubah lewat SQL di transaksi yang sama; query
    kolom selalu membaca database, sama seperti `existsById` di B.1.6.
  - `GET /auth/me` mengambil id lewat `CurrentUser`, jadi satu aturan berlaku untuk semua
    endpoint bertoken. Token sah ber-`sub` bukan angka di `/auth/me` kini 401, bukan 500.
  - Cadangan database `substrack` sebelum migrasi: `mysqldump --no-tablespaces
    --set-gtid-purged=OFF substrack` dengan pengguna `substrack` dan password lewat
    `MYSQL_PWD`, saat backend mati. `--single-transaction` tidak bisa dipakai karena pengguna
    `substrack` tidak punya hak FLUSH (dipakai table lock bawaan). Tanpa
    `--set-gtid-purged=OFF` file memuat `GTID_PURGED` yang membuat pemulihan oleh pengguna
    `substrack` gagal. File cadangan berizin 600 dan disimpan di luar repo.

- Keputusan P.1.2 (US-17; architecture 7.5.2–7.5.4 repo aplikasi):
  - Ketiga endpoint ada di `AuthController` (path `/auth/me`), logikanya di `ProfileService`.
    Pengenal pelanggaran `uk_users_email` dipindah ke helper `auth.EmailUnik`, dipakai register
    dan ganti email.
  - Urutan: `CurrentUser` (401) → `@Valid` (400) → password saat ini → aturan bisnis. Password
    salah dijawab 400 `VALIDATION` `errors.currentPassword` "Password saat ini salah", bukan
    401. `currentPassword` > 72 byte langsung dianggap salah tanpa BCrypt.
  - Nama: compact constructor `trim()`, kosong → `null`; `@Size(max = 50)` (unit UTF-16) dan
    `@Pattern("[^\\p{Cc}\\p{Zl}\\p{Zp}]*")`. `trim()` Java juga membuang karakter kontrol
    di tepi, jadi yang ditolak hanya yang di tengah. Body `{}` = `null` = nama dihapus
    (record tidak bisa membedakan kunci yang tidak dikirim dari null).
  - Email: aturan dan normalisasi sama persis dengan `RegisterRequest`; password baru sama
    persis dengan `RegisterRequest.password`. Keduanya dijaga test refleksi
    `ProfileRequestTest`. Email sama dengan sekarang → 200 tanpa UPDATE; lalu
    `existsByEmailAndIdNot`; balapan → `DataIntegrityViolationException` → 409.
  - "Password baru harus berbeda" dibandingkan dengan `equals` terhadap `currentPassword` yang
    sudah terbukti cocok (keduanya ≤ 72 byte), tanpa BCrypt kedua.
  - Ganti password: satu `Instant` dipotong ke detik dipakai untuk `password_changed_at` dan
    `iat` token baru (`TokenService.buat(user, iat)`), di dalam satu transaksi. Jawaban
    `LoginResponse`. Test memakai token lama ber-`iat` satu menit lalu, karena token login di
    detik yang sama tetap lolos (batasan K1).

## Backlog (belum dijadwalkan; jangan dikerjakan tanpa persetujuan)

- **BL-API-1** (ditemukan saat uji manual P.1.2, 11 Des 2026): bila baris header HTTP diawali
  spasi (lipatan baris usang, misalnya ` Authorization: Bearer …`), server menjawab 401
  **tanpa body** ProblemDetail, juga di endpoint lama (`GET /subscriptions`, `GET /auth/me`).
  Keputusan B.1.4 menghendaki semua 401 ber-body `UNAUTHORIZED` dari `GlobalExceptionHandler`.
  Aplikasi tidak pernah mengirim header seperti itu. Penyebab belum diselidiki. Rincian:
  `docs/progress.md` repo aplikasi, entri P.1.2.

## Rahasia

- Rahasia (password database, JWT secret) hanya di `.env` (izin 600) atau variabel environment.
  `.env` ada di `.gitignore`; contohnya di `.env.example` **tanpa nilai**.
- Jangan pernah menampilkan nilai rahasia di output, log, laporan, atau commit.
- Sebelum commit, pastikan `.env` tidak ikut: `git check-ignore .env` dan `git status`.
- `git config user.email` di repo ini memakai alamat noreply GitHub.

## Aturan test

- Setiap aturan bisnis yang diimplementasikan punya test; sebut nomor BR/US di komentar test.
- Semua test berjalan dengan profil `test` (diaktifkan `maven-surefire-plugin`) dan database
  `substrack_test`. Test tidak pernah menyentuh database `substrack`.
- MySQL harus menyala sebelum `./mvnw test`.

## Gaya kode

- Indentasi 4 spasi. Kelas PascalCase, metode dan variabel camelCase, konstanta UPPER_SNAKE.
- Nama test boleh bahasa Indonesia dan mendeskripsikan perilaku
  (`emailGandaDitolakDenganPesan`).
- Komentar dan Javadoc bahasa Indonesia, menjelaskan alasan, bukan mengulang kode.
- File SQL Flyway tidak pernah diubah setelah di-commit; perubahan skema = file migrasi baru.

## Perintah

- Nyalakan MySQL: `mysql.server start`
- Test: `./mvnw test`
- Jalankan: `./mvnw spring-boot:run`
- Cek: `curl localhost:8080/actuator/health`

## Aturan kerja

1. Untuk tugas yang menyentuh lebih dari satu file: jelaskan rencana (file yang dibuat/diubah)
   dan tunggu persetujuan saya sebelum menulis kode.
2. Kerjakan satu tugas per sesi. Ubah hanya file yang relevan dengan tugas itu. Jangan
   refactor, rename, atau memformat ulang file lain.
3. Jangan mengubah `pom.xml`, migrasi Flyway yang sudah di-commit, atau konfigurasi security
   tanpa menyebutkannya di rencana.
4. Jangan menghapus atau melemahkan test agar lulus. Kalau test lama gagal, laporkan dan
   jelaskan.
5. Perbaiki penyebab error, bukan gejalanya. Jangan membungkam error dengan `catch` umum.
6. Setelah selesai: jalankan `./mvnw test` (harus lulus), lalu ringkas file yang diubah,
   alasannya, dan cara saya mengujinya secara manual.
7. Perbarui tabel status di `README.md`. Catatan keputusan penting ditulis juga di
   `docs/progress.md` repo aplikasi, tetapi hanya bila saya mengizinkan perubahan di repo itu.
8. Saya sedang belajar Spring Boot: jelaskan konsep Java/Spring baru yang kamu pakai dengan
   bahasa sederhana.
9. Kalau requirements ambigu atau bertentangan dengan permintaan saya, tanyakan dulu.
10. Laporan dalam bahasa Indonesia.
