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

## Persiapan sekali saja

1. Pasang MySQL lewat Homebrew (`brew install mysql`) bila belum ada.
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

3. Buat `.env` dari contoh, isi password dan JWT secret dengan nilai acak, lalu batasi
   izinnya:

   ```sh
   cp .env.example .env
   chmod 600 .env
   ```

   `.env` tidak pernah di-commit (ada di `.gitignore`). Aplikasi membacanya otomatis, jadi
   tidak perlu `source .env`.

## Menjalankan

> **MySQL harus dinyalakan dulu** (`mysql.server start`) sebelum `./mvnw test` atau
> menjalankan server. Test juga membutuhkan database (`substrack_test`), jadi tanpa MySQL
> semua test gagal saat aplikasi mencoba tersambung.

```sh
mysql.server start            # cek: mysqladmin -u root ping → "mysqld is alive"
./mvnw test                   # semua test, memakai database substrack_test
./mvnw spring-boot:run        # server di http://localhost:8080
```

Setelah server jalan:

| Alamat | Isi |
|---|---|
| `http://localhost:8080/actuator/health` | `{"status":"UP"}` bila server dan database siap |
| `http://localhost:8080/swagger-ui.html` | Dokumentasi API interaktif (Swagger UI) |
| `http://localhost:8080/v3/api-docs` | Spesifikasi OpenAPI (JSON) |

Server mendengarkan di semua antarmuka jaringan, jadi iPhone atau HP Android di Wi-Fi yang
sama bisa memakai `http://<IP MacBook>:8080`. Cek dari Safari HP:
`http://<IP MacBook>:8080/actuator/health`. IP MacBook: `ipconfig getifaddr en0`. Saat
pertama kali, macOS bisa menanyakan izin firewall untuk Java; pilih Allow.

Mematikan MySQL setelah selesai: `mysql.server stop`.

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

# Profil pemilik token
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
└── config/                         # aturan akses HTTP, BCrypt, kunci JWT, skema Swagger
src/main/resources/
├── application.yml                 # konfigurasi umum, JSON ketat; rahasia dari .env
├── application-test.yml            # profil test: database substrack_test
└── db/migration/
    ├── V1__init.sql                # tabel users, categories, catalog_services, subscriptions
    └── V2__seed.sql                # 6 kategori + 25 layanan katalog (sama dengan seed aplikasi)
src/test/java/com/hafizadra/substrack/api/
├── schema/                         # test CHECK, FK, UNIQUE, zona waktu, dan seed
├── auth/                           # test register, login, dan /auth/me lewat MockMvc
├── category/, catalog/             # test isi, urutan, filter active, akses publik, Swagger
├── subscription/                   # test baca, buat, ubah (version/409), hapus, jalur cadangan
├── config/                         # unit test panjang kunci JWT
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
| B.1.9 | Siap demo: README, Swagger, akses dari iPhone | Belum |
