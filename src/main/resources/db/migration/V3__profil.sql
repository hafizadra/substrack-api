-- V3: profil pengguna (US-17, tugas P.1.1). Migrasi pertama setelah B.1.
-- Kedua kolom nullable dan sengaja TIDAK diisi untuk baris lama:
-- * display_name NULL = nama tampilan belum diisi.
-- * password_changed_at NULL = password belum pernah diganti, sehingga token yang sudah
--   tersimpan di HP (termasuk akun demo) tetap sah. Mengisinya dengan NOW() akan
--   mencabut semua token yang ada (CurrentUser menolak iat < password_changed_at).
-- display_name memakai collation bawaan tabel (utf8mb4_0900_ai_ci, NO PAD): nama hanya
-- label, tidak dibandingkan untuk keunikan. NO PAD membuat 'Budi ' tidak sama dengan
-- 'Budi', jadi CHECK TRIM di bawah benar-benar menolak spasi di tepi.
-- Karakter kontrol dan baris baru ditolak di Service (P.1.2), karena TRIM MySQL hanya
-- membuang spasi.

ALTER TABLE users
    ADD COLUMN display_name        VARCHAR(50) NULL AFTER email,
    ADD COLUMN password_changed_at DATETIME(3) NULL AFTER password_hash,
    ADD CONSTRAINT chk_users_display_name CHECK (
        display_name IS NULL
        OR (CHAR_LENGTH(display_name) BETWEEN 1 AND 50
            AND display_name = TRIM(display_name)));
