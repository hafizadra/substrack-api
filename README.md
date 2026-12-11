# SubsTrack API

Backend untuk aplikasi mobile **SubsTrack** (repo aplikasi:
[hafizadra/substrack](https://github.com/hafizadra/substrack)). Menyediakan akun pengguna
(daftar dan masuk dengan JWT) dan penyimpanan langganan di server, supaya data di aplikasi bisa
disinkronkan. Bagian dari Tahap 2 tugas perorangan mata kuliah Mobile App Development,
Informatika Universitas Ciputra.

Server hanya dijalankan lokal di MacBook untuk pengembangan dan presentasi, tanpa hosting.

## Teknologi

- Java 21, Spring Boot 4.2.0, Maven Wrapper (`./mvnw`, tidak perlu memasang Maven)
- MySQL 9.5 (Homebrew), skema dikelola Flyway
- Spring Security + OAuth2 Resource Server (JWT HS256)
- springdoc-openapi (Swagger UI)

## Arsitektur

```text
 Aplikasi SubsTrack (Flutter)  ·  Swagger UI  ·  curl
                │  HTTP + JSON, header Authorization: Bearer <JWT>
                ▼
 ┌─ Spring Security ───────────────────────────────────────────┐
 │  periksa token JWT (HS256), alamat publik vs wajib token     │
 └──────────────────────────────────────────────────────────────┘
                ▼
 Controller   terima request, validasi bentuk body (@Valid), bentuk JSON jawaban
                ▼
 Service      aturan bisnis (BR-xx), pemilik data, transaksi, version (409)
                ▼
 Repository   Spring Data JPA: query ke tabel
                ▼
 MySQL        skema lewat Flyway, CHECK dan foreign key sebagai pengaman kedua

 GlobalExceptionHandler: setiap error dari lapis mana pun → ProblemDetail + code + errors
```

Alurnya satu arah: Controller tidak pernah memanggil Repository langsung, dan aturan bisnis
hanya ada di Service. Request dan respons memakai `record` Java (DTO) yang terpisah dari
entity, jadi entity database tidak pernah dikirim apa adanya sebagai JSON. Aturan penting
ditegakkan dua kali: di Service (pesan bahasa Indonesia yang jelas) dan sebagai CHECK di tabel.

Kode dikelompokkan per fitur, bukan per lapis: `auth`, `user`, `category`, `catalog`,
`subscription`, ditambah `common` (format error) dan `config` (security, JWT, Swagger). Lihat
[Struktur](#struktur).

## Daftar endpoint

Semua path API diawali `/api/v1`. "Token" berarti wajib header `Authorization: Bearer
<accessToken>`; tanpa token yang sah jawabannya `401` `UNAUTHORIZED`.

| Metode | Path | Token | Kode jawaban |
|---|---|---|---|
| GET | `/actuator/health` | – | 200 |
| POST | `/api/v1/auth/register` | – | 201, 400, 409 email sudah digunakan |
| POST | `/api/v1/auth/login` | – | 200, 400, 401 email atau password salah |
| GET | `/api/v1/auth/me` | ✓ | 200, 401 |
| PATCH | `/api/v1/auth/me` | ✓ | 200, 400, 401 |
| PUT | `/api/v1/auth/me/email` | ✓ | 200, 400 (termasuk password saat ini salah), 401, 409 email sudah digunakan |
| PUT | `/api/v1/auth/me/password` | ✓ | 200 token baru, 400 (termasuk password saat ini salah), 401 |
| GET | `/api/v1/categories` | – | 200 |
| GET | `/api/v1/catalog-services?active=` | – | 200, 400 |
| GET | `/api/v1/subscriptions` | ✓ | 200, 401 |
| GET | `/api/v1/subscriptions/{id}` | ✓ | 200, 400, 401, 404 |
| POST | `/api/v1/subscriptions` | ✓ | 201 baru, 200 `clientRef` sudah ada, 400, 401 |
| PUT | `/api/v1/subscriptions/{id}` | ✓ | 200, 400, 401, 404, 409 `version` lama |
| DELETE | `/api/v1/subscriptions/{id}` | ✓ | 204, 400, 401, 404 |

Kesalahan tak terduga dijawab `500` `INTERNAL_ERROR` tanpa detail internal. Langganan milik
pengguna lain selalu dijawab `404`, sama dengan yang tidak ada. Contoh `curl` dan detail
aturan setiap endpoint ada di bagian [Endpoint auth](#endpoint-auth) dan sesudahnya.

## Menjalankan dari nol

Langkah 1–4 cukup sekali; langkah 5–7 setiap kali bekerja.

1. Pasang MySQL lewat Homebrew (`brew install mysql`) bila belum ada. Java 21 juga harus
   terpasang (`java -version`); Maven tidak perlu karena ada `./mvnw`.
2. Nyalakan MySQL, lalu buat database dan pengguna khusus aplikasi. `<password>` sama dengan
   `SUBSTRACK_DB_PASSWORD` di `.env` (langkah 3):

   ```sh
   mysql.server start
   mysql -u root
   ```

   ```sql
   CREATE DATABASE substrack      CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
   CREATE DATABASE substrack_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
   CREATE USER 'substrack'@'localhost' IDENTIFIED BY '<password>';
   GRANT ALL PRIVILEGES ON substrack.*      TO 'substrack'@'localhost';
   GRANT ALL PRIVILEGES ON substrack_test.* TO 'substrack'@'localhost';
   ```

3. Buat `.env` dari contoh, isi password dan JWT secret dengan nilai acak (cara membuatnya
   tertulis di `.env.example`), lalu batasi izinnya:

   ```sh
   cp .env.example .env
   chmod 600 .env
   ```

   `.env` tidak pernah di-commit (ada di `.gitignore`). Aplikasi membacanya otomatis, jadi
   tidak perlu `source .env`. JWT secret kurang dari 32 byte membuat aplikasi menolak start.
4. Tabel dan data awal (6 kategori, 25 layanan katalog) dibuat otomatis oleh Flyway saat
   server pertama kali jalan. Tidak ada SQL lain yang perlu dijalankan.
5. Nyalakan MySQL (wajib sebelum test maupun server; test memakai database
   `substrack_test`, jadi tanpa MySQL semua test gagal):

   ```sh
   mysql.server start            # cek: mysqladmin -u root ping → "mysqld is alive"
   ```

6. Jalankan test, lalu server:

   ```sh
   ./mvnw test                   # semua test, memakai database substrack_test
   ./mvnw spring-boot:run        # server di http://localhost:8080
   ```

7. Cek di browser:

   | Alamat | Isi |
   |---|---|
   | `http://localhost:8080/actuator/health` | `{"status":"UP"}` bila server dan database siap |
   | `http://localhost:8080/swagger-ui.html` | Dokumentasi API interaktif (Swagger UI) |
   | `http://localhost:8080/v3/api-docs` | Spesifikasi OpenAPI (JSON) |

Mematikan: `Ctrl+C` di terminal server, lalu `mysql.server stop`.

## Demo

### Skrip alur penuh (`scripts/demo.sh`)

Dengan server menyala, satu perintah menjalankan alur lengkap dan menandai setiap langkah ✓
atau ✗ menurut kode HTTP yang diharapkan:

```sh
./scripts/demo.sh                              # ke http://localhost:8080
./scripts/demo.sh --pause                      # berhenti di setiap langkah (Enter = lanjut)
./scripts/demo.sh http://$(ipconfig getifaddr en0):8080   # lewat IP Mac
```

| # | Langkah | Diharapkan |
|---|---|---|
| 1 | `GET /actuator/health` | 200 |
| 2 | Register akun demo baru | 201 |
| 3 | Login, simpan token | 200 |
| 4 | `GET /categories` (tanpa token) | 200 |
| 5 | `POST /subscriptions` Netflix | 201, `version` 0 |
| 6 | `GET /subscriptions/{id}` | 200 |
| 7 | `PUT` harga baru dengan `version` 0 | 200, `version` 1 |
| 8 | `PUT` lagi dengan `version` 0 yang sudah lama | 409 `SUBSCRIPTION_CONFLICT` |
| 9 | `DELETE /subscriptions/{id}` | 204 |
| 10 | `GET /subscriptions/{id}` | 404 `SUBSCRIPTION_NOT_FOUND` |

Setiap jalan memakai email baru (`demo-<waktu>-<pid>@substrack.test`), jadi skrip bisa
diulang. Di akhir, termasuk bila skrip berhenti di tengah atau dihentikan `Ctrl+C`, akun demo
dihapus langsung dari MySQL dengan kredensial dari `.env` (langganannya ikut terhapus karena
`ON DELETE CASCADE`). Password database dioper lewat `MYSQL_PWD` dan tidak pernah dicetak;
token hanya ditampilkan 12 karakter pertama. Kode keluar skrip `0` bila semua langkah sesuai.
Butuh `curl`, `jq` (bawaan macOS), dan `mysql` (Homebrew).

### Lewat Swagger UI

Buka `http://localhost:8080/swagger-ui.html`. Setiap endpoint punya ringkasan dan daftar
kode jawaban, dan endpoint dengan body sudah berisi contoh siap kirim (tombol *Try it out*):

1. **Auth → register**, *Execute* (contoh `demo@substrack.test`; kedua kali dijawab 409).
2. **Auth → login**, *Execute*, salin `accessToken`.
3. Tombol **Authorize**, tempel token **tanpa** kata `Bearer`.
4. **Langganan → POST**: pilih contoh `bulanan`, `trial`, atau `tahunan` dari menu *Examples*.
5. **Langganan → PUT**: isi `id` dari langkah 4; contoh `ubahHarga` membawa `version` 0.
   Jalankan dua kali: yang kedua dijawab 409.
6. **Langganan → DELETE**, lalu **GET** id yang sama → 404.

Akun `demo@substrack.test` dari Swagger tidak dihapus otomatis. Bila ingin bersih:
`DELETE FROM users WHERE email = 'demo@substrack.test';` di database `substrack`.

## Akses dari iPhone (lewat hotspot)

Cara utama yang sudah teruji: Mac dan iPhone tersambung ke **hotspot yang sama**, lalu
Safari iPhone membuka `http://<IP Mac>:8080`. Server mendengarkan di semua antarmuka jaringan
(`server.address` tidak diatur), jadi tidak ada konfigurasi tambahan di sisi server. Uji ini
hanya memakai Safari; aplikasi SubsTrack tidak perlu dipasang.

Lalu lintas antara Mac dan iPhone di hotspot yang sama tetap di jaringan lokal hotspot itu,
tidak lewat internet, jadi demo tidak memakai kuota.

1. **Sambungkan Mac dan iPhone ke hotspot yang sama.**
2. **Cek IP Mac setiap kali sebelum demo.** IP Mac bisa berubah setiap kali tersambung ulang
   ke hotspot, jadi jangan memakai IP dari sesi sebelumnya:

   ```sh
   ipconfig getifaddr en0   # bila kosong, antarmuka jaringannya en1:
   ipconfig getifaddr en1
   ```

3. **Firewall macOS.** Cek: `/usr/libexec/ApplicationFirewall/socketfilterfw --getglobalstate`.
   - `disabled`: tidak ada yang perlu diatur.
   - `enabled`: saat server pertama kali jalan macOS bisa bertanya "Allow incoming
     connections" untuk `java`; pilih **Allow**. Bila tidak muncul: System Settings →
     Network → Firewall → Options → `+` → pilih `java` dari
     `$(/usr/libexec/java_home -v 21)/bin`, set *Allow incoming connections*. Pastikan
     *Block all incoming connections* mati.
4. **Cek dari Mac dulu** lewat IP, bukan `localhost` (ganti `en0` dengan `en1` bila perlu):
   `curl http://$(ipconfig getifaddr en0):8080/actuator/health` → `{"status":"UP",...}`.
   Atau jalankan seluruh demo: `./scripts/demo.sh http://$(ipconfig getifaddr en0):8080`.
5. **Safari iPhone**: buka `http://<IP Mac>:8080/actuator/health`, harus tampil
   `{"status":"UP"...}`. Ketik `http://` lengkap supaya Safari tidak mencari di mesin
   pencari. Swagger juga bisa dibuka di `http://<IP Mac>:8080/swagger-ui.html`.
6. **Bila tidak terbuka** padahal langkah 4 berhasil: pastikan iPhone benar-benar di hotspot
   yang sama dengan Mac, lalu ulangi langkah 2 (IP mungkin sudah berubah).

Wi-Fi biasa juga bisa dipakai dengan langkah yang sama, tetapi jaringan kampus atau umum
sering memblokir koneksi antarperangkat (*client isolation*); karena itu hotspot menjadi cara
utama.

## Endpoint auth

Semua alamat API diawali `/api/v1`. Selain register, login, daftar kategori dan katalog, health
check, dan Swagger, setiap
permintaan wajib membawa header `Authorization: Bearer <accessToken>`. Tanpa token yang sah
jawabannya `401` dengan `code: "UNAUTHORIZED"`. Token berlaku 7 hari dan tidak ada refresh
token; setelah kedaluwarsa, aplikasi login ulang.

```sh
# Daftar (US-01)
curl -i -X POST localhost:8080/api/v1/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"budi@mail.com","password":"rahasia123"}'

# Masuk: simpan accessToken dari respons
TOKEN=$(curl -s -X POST localhost:8080/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"budi@mail.com","password":"rahasia123"}' \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["accessToken"])')

# Profil pemilik token. displayName null bila belum diisi (US-17):
# {"id":7,"email":"budi@mail.com","displayName":null,"role":"USER","createdAt":"..."}
curl -i localhost:8080/api/v1/auth/me -H "Authorization: Bearer $TOKEN"

# Token salah → 401 UNAUTHORIZED
curl -i localhost:8080/api/v1/auth/me -H 'Authorization: Bearer salah'
```

Login yang gagal, baik karena email tidak terdaftar maupun password salah, selalu dijawab
`401` `INVALID_CREDENTIALS` "Email atau password salah" dengan isi yang identik.

Di Swagger UI, tombol **Authorize** menerima `accessToken` (tanpa kata `Bearer`) dan
memakainya untuk endpoint bergembok, misalnya `/auth/me`.

## Endpoint kategori dan katalog

Data referensi untuk aplikasi, publik tanpa token (hanya GET). Header `Authorization` di kedua
alamat ini diabaikan, jadi token lama atau rusak yang masih terkirim tidak membuatnya gagal.
Di Swagger UI keduanya tidak bergembok. Respons berupa array JSON, urut `id` naik, dan ID-nya
sama dengan seed di aplikasi.

```sh
# 6 kategori: [{"id":1,"name":"Hiburan","icon":"movie","color":"#E11D48"}, ...]
curl -s localhost:8080/api/v1/categories

# Katalog layanan: bawaan hanya yang aktif (25 layanan seed)
# [{"id":1,"name":"Netflix","categoryId":1,"logoAsset":null,"cancellationUrl":null,"isActive":true}, ...]
curl -s localhost:8080/api/v1/catalog-services

# Hanya layanan yang dinonaktifkan (US-14); seed tidak punya, jadi []
curl -s 'localhost:8080/api/v1/catalog-services?active=false'

# Nilai selain true/false → 400 VALIDATION, errors.active
curl -i 'localhost:8080/api/v1/catalog-services?active=abc'
```

Keputusan desainnya (urutan, bawaan filter, kenapa token diabaikan) tercatat di
[AGENTS.md](AGENTS.md) bagian "Keputusan B.1.5".

## Endpoint langganan

Wajib token. Setiap pengguna hanya melihat langganannya sendiri; id pengguna diambil dari
token, tidak pernah dari request. Langganan milik pengguna lain dijawab sama persis dengan
langganan yang tidak ada: `404` `SUBSCRIPTION_NOT_FOUND` "Langganan tidak ditemukan."
Token yang sah tetapi akunnya sudah dihapus dijawab `401` `UNAUTHORIZED`.

```sh
# Daftar milik pemegang token, urut nextPaymentDate naik lalu id naik; [] bila belum ada
curl -s localhost:8080/api/v1/subscriptions -H "Authorization: Bearer $TOKEN"

# Satu langganan. Kunci null tetap dikirim; tanggal "YYYY-MM-DD", enum huruf besar:
# {"id":7,"clientRef":"...","name":"Netflix","priceIdr":54990,"billingPeriod":"MONTHLY",
#  "billingDay":12,"billingMonth":null,"nextPaymentDate":"2026-12-12","status":"ACTIVE",
#  "statusChangedAt":"2026-12-08","categoryId":1,"catalogServiceId":1,"reminderDaysBefore":3,
#  "trialStartDate":null,"trialEndDate":null,"priceAfterTrialIdr":null,"isConverted":false,
#  "version":0,"createdAt":"2026-12-08T10:00:00Z","updatedAt":"2026-12-08T10:00:00Z"}
curl -i localhost:8080/api/v1/subscriptions/7 -H "Authorization: Bearer $TOKEN"

# Id bukan angka → 400 VALIDATION, errors.id
curl -i localhost:8080/api/v1/subscriptions/abc -H "Authorization: Bearer $TOKEN"
```

### Membuat langganan (`POST /api/v1/subscriptions`)

Body memakai kunci yang sama dengan respons, tanpa `id`, `version`, `createdAt`, `updatedAt`
(milik server) dan tanpa `userId` (selalu dari token; bila dikirim, diabaikan). Wajib:
`name`, `priceIdr`, `billingPeriod`, `billingDay`, `nextPaymentDate`, `status`,
`statusChangedAt`. Kolom lain boleh null. Uang harus bilangan bulat JSON (`54990`; bukan
`54990.5` atau `"54990"`), tanggal `"YYYY-MM-DD"`, enum huruf besar.

| Aturan | Kolom yang ditandai |
|---|---|
| BR-08: biaya dan harga setelah trial 1–100.000.000 | `priceIdr`, `priceAfterTrialIdr` |
| BR-03: `billingDay` 1–31; `billingMonth` wajib untuk YEARLY dan dilarang untuk siklus lain | `billingDay`, `billingMonth` |
| BR-04: pengingat 1, 3, 7, atau null (mati); 7 ditolak untuk WEEKLY | `reminderDaysBefore` |
| BR-06: TRIAL wajib `trialStartDate`, `trialEndDate`, `priceAfterTrialIdr`, dan `priceIdr` = `priceAfterTrialIdr` | kolom yang kurang / `priceIdr` |
| US-12 AC5: `trialEndDate` ≥ `trialStartDate` (boleh sama) | `trialEndDate` |
| `categoryId`, `catalogServiceId` harus ada (katalog nonaktif boleh) | kolom itu |

Pelanggaran dijawab `400` `VALIDATION` dengan `errors.<kolom>` berbahasa Indonesia. Rentang
tanggal BR-13 tidak dicek server karena bergantung pada "hari ini" di HP.

**`clientRef` aman diulang.** Bila `clientRef` dikirim dan sudah pernah dipakai pengguna ini,
server tidak menyimpan apa pun dan menjawab `200` dengan data yang tersimpan, **walaupun isi
body berbeda** (body baru diabaikan; perubahan dikirim lewat PUT). Bila tidak dikirim, server
membuat UUID, sehingga setiap POST seperti itu membuat langganan baru. Format `clientRef`:
huruf, angka, `-`, `_`, maksimal 64 karakter.

```sh
# Baru → 201 Created, header Location: http://localhost:8080/api/v1/subscriptions/<id>
curl -i localhost:8080/api/v1/subscriptions -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{
    "clientRef": "demo-netflix-1", "name": "Netflix", "priceIdr": 54990,
    "billingPeriod": "MONTHLY", "billingDay": 12, "nextPaymentDate": "2026-12-12",
    "status": "ACTIVE", "statusChangedAt": "2026-12-08",
    "categoryId": 1, "catalogServiceId": 1, "reminderDaysBefore": 3 }'

# Perintah yang sama diulang → 200 OK, id sama, tidak ada baris baru

# Free trial (BR-06): priceIdr sama dengan priceAfterTrialIdr
curl -i localhost:8080/api/v1/subscriptions -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{
    "name": "Spotify", "priceIdr": 59990, "billingPeriod": "MONTHLY", "billingDay": 31,
    "nextPaymentDate": "2026-12-31", "status": "TRIAL", "statusChangedAt": "2026-12-08",
    "trialStartDate": "2026-12-01", "trialEndDate": "2026-12-31", "priceAfterTrialIdr": 59990 }'

# Mingguan dengan pengingat 7 hari → 400, errors.reminderDaysBefore (BR-04)
curl -i localhost:8080/api/v1/subscriptions -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{
    "name": "Koran", "priceIdr": 10000, "billingPeriod": "WEEKLY", "billingDay": 5,
    "nextPaymentDate": "2026-12-12", "status": "ACTIVE", "statusChangedAt": "2026-12-08",
    "reminderDaysBefore": 7 }'
```

### Mengubah langganan (`PUT /api/v1/subscriptions/{id}`)

Body berisi **seluruh** isi langganan (kunci sama dengan POST, tanpa `clientRef`) ditambah
`version` dari GET terakhir. Kunci yang tidak dikirim dianggap null; tidak ada perubahan
sebagian. Aturan validasinya sama persis dengan POST (tabel di atas). `id`, `clientRef`,
`userId`, `createdAt`, dan `updatedAt` di body diabaikan, jadi objek hasil GET boleh dikirim
balik apa adanya.

| Keadaan | Jawaban |
|---|---|
| Berhasil | `200` dengan data baru; `version` naik satu, `updatedAt` baru, `createdAt` tetap |
| Isi sama persis dengan yang tersimpan | `200`; `version` dan `updatedAt` tidak berubah |
| `version` tidak sama dengan yang tersimpan (sudah diubah perangkat lain) | `409` `SUBSCRIPTION_CONFLICT` "Langganan ini sudah diubah sejak terakhir dimuat. Muat ulang lalu coba lagi." |
| `version` tidak dikirim atau negatif | `400` `VALIDATION`, `errors.version` |
| Id tidak ada atau milik pengguna lain | `404` `SUBSCRIPTION_NOT_FOUND` |

Urutan pemeriksaan: token (401), validasi (400), pemilik (404), lalu `version` (409).

```sh
# Ubah harga; version harus sama dengan hasil GET terakhir → 200, version menjadi 1
curl -i -X PUT localhost:8080/api/v1/subscriptions/7 -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{
    "name": "Netflix", "priceIdr": 65990, "billingPeriod": "MONTHLY", "billingDay": 12,
    "nextPaymentDate": "2026-12-12", "status": "ACTIVE", "statusChangedAt": "2026-12-08",
    "categoryId": 1, "catalogServiceId": 1, "reminderDaysBefore": 3, "version": 0 }'

# Perintah yang sama diulang (version 0 sudah lama) → 409 SUBSCRIPTION_CONFLICT
# Diulang dengan "version": 1 tanpa mengubah isi → 200, version TETAP 1 (tidak ada perubahan)
# Diulang dengan "version": 1 dan harga lain → 200, version menjadi 2
```

### Menghapus langganan (`DELETE /api/v1/subscriptions/{id}`)

Hapus permanen, `204` tanpa body. Tidak membawa `version`. Id yang tidak ada, sudah dihapus,
atau milik pengguna lain dijawab `404` `SUBSCRIPTION_NOT_FOUND`, termasuk DELETE kedua kali
untuk id yang sama: tidak ada jejak bahwa data itu pernah ada, dan menjawab 204 untuk id yang
tidak ada berarti juga menjawab 204 untuk id milik orang lain. Bagi aplikasi, 404 pada DELETE
berarti datanya memang sudah tidak ada.

```sh
curl -i -X DELETE localhost:8080/api/v1/subscriptions/7 -H "Authorization: Bearer $TOKEN"   # 204
curl -i localhost:8080/api/v1/subscriptions/7 -H "Authorization: Bearer $TOKEN"             # 404
```

## Perbedaan dengan proposal AFL 1

Proposal AFL 1 merancang delapan tabel, sama dengan desain database proyek Software
Engineering. Implementasi Tahap 2 mengikuti aplikasi yang sudah berjalan offline-first (skema
Drift), sehingga beberapa tabel digabung, ditambah, atau ditunda:

| Tabel di proposal | Status di implementasi | Alasan |
|---|---|---|
| `users` | Ada | Akun dan login (US-01) |
| `categories` | Ada | Data referensi; ID sama dengan seed aplikasi |
| `subscriptions` | Ada | Inti aplikasi |
| `free_trials` | Digabung ke `subscriptions` (kolom `trial_start_date`, `trial_end_date`, `price_after_trial_idr`, `is_converted`) | Hubungannya satu-satu dengan langganan, dan sama dengan skema Drift di aplikasi |
| `catalog_services` | Tambahan (tidak ada di daftar proposal) | Dibutuhkan pemilih layanan US-03 |
| `reminders`, `notifications` | Tidak dibuat | Pengingat dijadwalkan di HP dengan flutter_local_notifications, sesuai proposal itu sendiri; MVP tidak membutuhkan server push |
| `payment_methods` | Ditunda ke Rilis 3 | US-10 |
| `activity_logs` | Ditunda ke Rilis 3 | US-16 |

Proposal juga menempatkan normalisasi biaya, perubahan status TRIAL → ACTIVE, dan pencatatan
log aktivitas di Service backend. Saat ini normalisasi biaya dan perubahan TRIAL → ACTIVE
dihitung di aplikasi, karena data offline-first dan harus benar walaupun server mati; hasilnya
disinkronkan ke server (B.3). Endpoint admin yang dibatasi peran `ADMIN` untuk katalog dan
kategori (US-14, US-15) ditunda ke Rilis 2; kolom `role` di `users` dan klaim `role` di JWT
sudah disiapkan untuk itu.

## Struktur

```text
src/main/java/com/hafizadra/substrack/api/
├── SubstrackApiApplication.java
├── auth/                           # register, login, GET /auth/me, token, CurrentUser
├── user/                           # entity User, repository, UserResponse
├── category/                       # GET /categories (entity Category, hanya baca)
├── catalog/                        # GET /catalog-services (entity CatalogService, filter active)
├── subscription/                   # GET, POST, PUT, DELETE /subscriptions, dibatasi pemilik token
├── common/                         # format error ProblemDetail (termasuk 500), validasi batas byte
└── config/                         # aturan akses HTTP, BCrypt, kunci JWT, judul dan skema Swagger
src/main/resources/
├── application.yml                 # konfigurasi umum, JSON ketat; rahasia dari .env
├── application-test.yml            # profil test: database substrack_test
└── db/migration/
    ├── V1__init.sql                # tabel users, categories, catalog_services, subscriptions
    ├── V2__seed.sql                # 6 kategori + 25 layanan katalog (sama dengan seed aplikasi)
    └── V3__profil.sql              # users.display_name, users.password_changed_at (US-17, P.1.1)
scripts/
└── demo.sh                         # demo alur penuh dengan curl, menghapus akun demonya sendiri
src/test/java/com/hafizadra/substrack/api/
├── schema/                         # test CHECK, FK, UNIQUE, zona waktu, dan seed
├── auth/                           # test register, login, dan /auth/me lewat MockMvc
├── category/, catalog/             # test isi, urutan, filter active, akses publik, Swagger
├── subscription/                   # test baca, buat, ubah (version/409), hapus, jalur cadangan
├── config/                         # unit test panjang kunci JWT; Swagger: judul, ringkasan, contoh body
└── common/                         # unit test handler error dan batas 72 byte
```

File migrasi yang sudah di-commit tidak pernah diubah; perubahan skema selalu lewat file
`V<n>__*.sql` baru. Flyway memberi peringatan bahwa MySQL 9.5 lebih baru dari versi yang
sudah diverifikasinya (9.4); peringatan ini diketahui dan tidak mengganggu.

Aturan kerja dan keputusan desain ada di [AGENTS.md](AGENTS.md).

## Status

| Tugas | Isi | Status |
|---|---|---|
| B.1.1 | Kerangka proyek, MySQL lokal, health check, Swagger | Selesai |
| B.1.2 | Skema MySQL (Flyway) dan data awal kategori/katalog | Selesai |
| B.1.3 | Daftar akun (register) | Selesai |
| B.1.4 | Masuk (login), JWT, `GET /auth/me` | Selesai |
| B.1.5 | `GET /categories`, `GET /catalog-services` | Selesai |
| B.1.6 | `GET /subscriptions`, `GET /subscriptions/{id}`, isolasi pemilik | Selesai |
| B.1.7 | `POST /subscriptions`: semua validasi, `clientRef` aman diulang | Selesai |
| B.1.8 | `PUT /subscriptions/{id}` dengan `version` (409 bila bentrok), `DELETE /subscriptions/{id}` | Selesai |
| B.1.9 | Siap demo: README, skrip demo, contoh di Swagger, akses dari iPhone | Selesai |
| P.1.1 | Migrasi V3 (`display_name`, `password_changed_at`), `displayName` di respons, token dicabut setelah ganti password | Selesai |
| P.1.2 | `PATCH /auth/me`, `PUT /auth/me/email`, `PUT /auth/me/password` | Selesai |

### P.1: profil (US-17)

P.1.1 (V3, `displayName` di respons, pencabutan token) dan P.1.2 (tiga endpoint profil) sudah
berjalan dan masuk [Daftar endpoint](#daftar-endpoint). Sumber kebenaran: repo aplikasi,
`docs/architecture.md` 7.5 dan `docs/requirements.md` US-17 (PR-1 … PR-9).

**P.1.1 — migrasi `V3__profil.sql`** (selesai 11 Des 2026):

```sql
ALTER TABLE users
    ADD COLUMN display_name        VARCHAR(50) NULL AFTER email,
    ADD COLUMN password_changed_at DATETIME(3) NULL AFTER password_hash,
    ADD CONSTRAINT chk_users_display_name CHECK (
        display_name IS NULL
        OR (CHAR_LENGTH(display_name) BETWEEN 1 AND 50
            AND display_name = TRIM(display_name)));
```

- Kedua kolom nullable dan tidak diisi untuk baris lama. `password_changed_at = NULL` berarti
  password belum pernah diganti, jadi token yang sudah ada tetap sah.
- `UserResponse` mendapat `displayName` (bisa `null`) di jawaban register, login, dan
  `GET /auth/me`.
- `CurrentUser` membaca `password_changed_at` lewat query kolom (`findStatusPasswordById`) dan
  menolak token dengan `iat` lebih awal dari nilai itu (dipotong ke detik) → 401
  `UNAUTHORIZED`. `GET /auth/me` ikut lewat `CurrentUser`. `SecurityConfig` dan `JwtConfig`
  tidak berubah. Rincian dan batasannya di [AGENTS.md](AGENTS.md) bagian "Keputusan P.1.1".
- Sebelum V3 pertama kali dijalankan pada database `substrack`, database itu dicadangkan
  ke `~/Documents/project/_review/substrack_sebelum_v3.sql` (di luar repo) dengan
  `mysqldump --no-tablespaces --set-gtid-purged=OFF substrack`. Database `substrack_test`
  tidak memerlukannya.

**P.1.2 — tiga endpoint** (selesai 11 Des 2026; semua wajib token):

| Metode | Path | Body | Kode jawaban |
|---|---|---|---|
| PATCH | `/api/v1/auth/me` | `{displayName}` (string atau `null`) | 200 `UserResponse`, 400 `errors.displayName`, 401 |
| PUT | `/api/v1/auth/me/email` | `{email, currentPassword}` | 200 `UserResponse`, 400 (`errors.email`, `errors.currentPassword`), 401, 409 `EMAIL_TAKEN` |
| PUT | `/api/v1/auth/me/password` | `{currentPassword, newPassword}` | 200 `LoginResponse` (token baru), 400 (`errors.currentPassword`, `errors.newPassword`), 401 |

- Nama: di-trim, kosong = dihapus (`null`), maks 50 karakter (unit UTF-16, sama dengan
  `String.length` Dart), tanpa baris baru, karakter kontrol, atau pemisah baris Unicode
  (U+2028/U+2029) → "Nama tidak boleh berisi baris baru". Body `{}` (kunci `displayName`
  tidak dikirim) sama dengan `null`: nama dihapus. Tidak memerlukan password.
- Password saat ini salah → 400 `VALIDATION` `errors.currentPassword` "Password saat ini
  salah" (bukan 401), diperiksa sebelum email unik.
- Email dinormalisasi seperti register; email sama dengan email sekarang → 200 tanpa
  perubahan; dipakai akun lain → 409 "Email sudah digunakan". Ganti email tidak mencabut token.
- Password baru: aturan sama dengan register; sama dengan password lama → 400
  `errors.newPassword`. Ganti password mengisi `password_changed_at` (dipotong ke detik) dan
  menjawab token baru dengan `iat` yang sama, jadi token lain milik akun itu ditolak.
- Urutan pemeriksaan: 401 (token, lewat `CurrentUser`) → 400 bentuk (`@Valid`) → 400 password
  saat ini → aturan bisnis. Password salah **dan** email dipakai sekaligus → 400, bukan 409.

```sh
# Nama tampilan; {"displayName":null} atau {} menghapusnya
curl -i -X PATCH localhost:8080/api/v1/auth/me -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"displayName":"Budi Santoso"}'

# Ganti email (wajib password saat ini). Token tetap berlaku.
curl -i -X PUT localhost:8080/api/v1/auth/me/email -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"email":"budi.baru@mail.com","currentPassword":"rahasia123"}'

# Ganti password: jawabannya token baru; $TOKEN lama sejak ini 401 UNAUTHORIZED
TOKEN=$(curl -s -X PUT localhost:8080/api/v1/auth/me/password -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"currentPassword":"rahasia123","newPassword":"rahasia456"}' \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["accessToken"])')
```

Di Swagger UI, setelah ganti password salin `accessToken` baru ke tombol **Authorize**; token
lama langsung ditolak.
