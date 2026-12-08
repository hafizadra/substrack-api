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

Semua alamat API diawali `/api/v1`. Selain register, login, health check, dan Swagger, setiap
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

## Struktur

```text
src/main/java/com/hafizadra/substrack/api/
├── SubstrackApiApplication.java
├── auth/                           # register, login, GET /auth/me, pembuatan token
├── user/                           # entity User, repository, UserResponse
├── common/                         # format error ProblemDetail, validasi batas byte
└── config/                         # aturan akses HTTP, BCrypt, kunci JWT, skema Swagger
src/main/resources/
├── application.yml                 # konfigurasi umum; rahasia dari .env
├── application-test.yml            # profil test: database substrack_test
└── db/migration/
    ├── V1__init.sql                # tabel users, categories, catalog_services, subscriptions
    └── V2__seed.sql                # 6 kategori + 25 layanan katalog (sama dengan seed aplikasi)
src/test/java/com/hafizadra/substrack/api/
├── schema/                         # test CHECK, FK, UNIQUE, zona waktu, dan seed
├── auth/                           # test register, login, dan /auth/me lewat MockMvc
├── config/                         # unit test panjang kunci JWT
└── common/validation/              # unit test batas 72 byte
```

File migrasi yang sudah di-commit tidak pernah diubah; perubahan skema selalu lewat file
`V<n>__*.sql` baru. Flyway memberi peringatan bahwa MySQL 9.5 lebih baru dari versi yang
sudah diverifikasinya (9.4); peringatan ini diketahui dan tidak mengganggu.

Paket `subscription`, `category`, dan `catalog` ditambahkan di tugas berikutnya. Aturan kerja dan keputusan desain ada di [AGENTS.md](AGENTS.md).

## Status

| Tugas | Isi | Status |
|---|---|---|
| B.1.1 | Kerangka proyek, MySQL lokal, health check, Swagger | Selesai |
| B.1.2 | Skema MySQL (Flyway) dan data awal kategori/katalog | Selesai |
| B.1.3 | Daftar akun (register) | Selesai |
| B.1.4 | Masuk (login), JWT, `GET /auth/me` | Selesai |
| B.1.5–B.1.9 | Kategori, katalog, CRUD langganan, siap demo | Belum |
