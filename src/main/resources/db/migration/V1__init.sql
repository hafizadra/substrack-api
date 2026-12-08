-- V1: skema awal SubsTrack API (tugas B.1.2).
-- Uang = INT rupiah. Tanggal tagihan/trial = DATE. Waktu = DATETIME(3) berisi UTC.
-- Kolom enum, email, dan client_ref memakai collation biner utf8mb4_0900_bin. Collation
-- bawaan utf8mb4_0900_ai_ci tidak membedakan huruf besar/kecil, sehingga 'active'
-- akan lolos CHECK IN ('ACTIVE', ...). Jangan utf8mb4_bin: collation itu PAD SPACE
-- (spasi di akhir diabaikan saat membandingkan), sehingga 'ACTIVE ' lolos CHECK dan
-- 'a@x.com ' dianggap sama dengan 'a@x.com'.
-- CHECK tidak memakai kolom yang punya aksi FK (user_id, category_id,
-- catalog_service_id) karena MySQL menolaknya.
-- Waktu tidak diberi DEFAULT CURRENT_TIMESTAMP: nilainya mengikuti zona sesi, dan
-- sesi di luar aplikasi (mysql CLI) bukan UTC. Aplikasi selalu mengisinya.

CREATE TABLE users (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    email         VARCHAR(254) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(10)  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL DEFAULT 'USER',
    created_at    DATETIME(3)  NOT NULL,
    updated_at    DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email),
    -- Email disimpan huruf kecil tanpa spasi di tepi (US-01).
    CONSTRAINT chk_users_email_normalized CHECK (email = LOWER(TRIM(email))),
    CONSTRAINT chk_users_email_format     CHECK (email LIKE '_%@_%'),
    CONSTRAINT chk_users_role             CHECK (role IN ('USER', 'ADMIN'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE categories (
    id    BIGINT      NOT NULL AUTO_INCREMENT,
    name  VARCHAR(50) NOT NULL,
    icon  VARCHAR(50) NOT NULL,
    color CHAR(7)     NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_categories_name   UNIQUE (name),
    CONSTRAINT chk_categories_name  CHECK (CHAR_LENGTH(TRIM(name)) > 0),
    CONSTRAINT chk_categories_icon  CHECK (CHAR_LENGTH(TRIM(icon)) > 0),
    CONSTRAINT chk_categories_color CHECK (color REGEXP '^#[0-9A-Fa-f]{6}$')
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE catalog_services (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    name             VARCHAR(100) NOT NULL,
    category_id      BIGINT       NOT NULL,
    logo_asset       VARCHAR(255) NULL,
    cancellation_url VARCHAR(500) NULL,                    -- US-13
    is_active        BOOLEAN      NOT NULL DEFAULT TRUE,   -- US-14: nonaktif, bukan hapus
    PRIMARY KEY (id),
    CONSTRAINT uk_catalog_services_name  UNIQUE (name),
    CONSTRAINT chk_catalog_services_name CHECK (CHAR_LENGTH(TRIM(name)) > 0),
    -- Kategori yang masih dipakai katalog tidak boleh dihapus.
    CONSTRAINT fk_catalog_services_category FOREIGN KEY (category_id)
        REFERENCES categories (id) ON DELETE RESTRICT,
    INDEX idx_catalog_services_category_id (category_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE subscriptions (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    user_id               BIGINT       NOT NULL,
    -- Penanda dari aplikasi agar POST aman diulang (B.1.7). Bila klien tidak
    -- mengirimnya, server mengisi UUID sendiri sebelum menyimpan.
    client_ref            VARCHAR(64)  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
    name                  VARCHAR(100) NOT NULL,
    price_idr             INT          NOT NULL,
    billing_period        VARCHAR(10)  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
    billing_day           INT          NOT NULL,
    billing_month         INT          NULL,
    next_payment_date     DATE         NOT NULL,
    status                VARCHAR(10)  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
    status_changed_at     DATE         NOT NULL,   -- BR-09
    category_id           BIGINT       NULL,       -- NULL = Tanpa Kategori
    catalog_service_id    BIGINT       NULL,
    -- NULL = pengingat mati (BR-04). Tanpa DEFAULT: nilai selalu dikirim eksplisit,
    -- supaya kolom yang lupa diisi tidak diam-diam menjadi pengingat 3 hari.
    reminder_days_before  INT          NULL,
    trial_start_date      DATE         NULL,
    trial_end_date        DATE         NULL,
    price_after_trial_idr INT          NULL,
    is_converted          BOOLEAN      NOT NULL DEFAULT FALSE,
    version               BIGINT       NOT NULL DEFAULT 0,   -- optimistic lock (B.1.8)
    created_at            DATETIME(3)  NOT NULL,
    updated_at            DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    -- Juga menjadi index untuk FK user_id dan filter "milik pengguna ini".
    CONSTRAINT uk_subscriptions_user_client_ref UNIQUE (user_id, client_ref),
    INDEX idx_subscriptions_user_next_payment (user_id, next_payment_date),
    INDEX idx_subscriptions_category_id (category_id),
    INDEX idx_subscriptions_catalog_service_id (catalog_service_id),
    CONSTRAINT fk_subscriptions_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_subscriptions_category FOREIGN KEY (category_id)
        REFERENCES categories (id) ON DELETE SET NULL,
    CONSTRAINT fk_subscriptions_catalog_service FOREIGN KEY (catalog_service_id)
        REFERENCES catalog_services (id) ON DELETE SET NULL,

    CONSTRAINT chk_subscriptions_client_ref CHECK (CHAR_LENGTH(TRIM(client_ref)) > 0),
    CONSTRAINT chk_subscriptions_name       CHECK (CHAR_LENGTH(TRIM(name)) BETWEEN 1 AND 100),
    CONSTRAINT chk_subscriptions_price      CHECK (price_idr BETWEEN 1 AND 100000000),   -- BR-08
    CONSTRAINT chk_subscriptions_billing_period
        CHECK (billing_period IN ('WEEKLY', 'MONTHLY', 'QUARTERLY', 'YEARLY')),
    CONSTRAINT chk_subscriptions_billing_day   CHECK (billing_day BETWEEN 1 AND 31),   -- BR-03
    CONSTRAINT chk_subscriptions_billing_month CHECK (billing_month BETWEEN 1 AND 12),
    -- BR-03: YEARLY wajib billing_month; siklus lain wajib NULL.
    CONSTRAINT chk_subscriptions_yearly_month
        CHECK ((billing_period = 'YEARLY') = (billing_month IS NOT NULL)),
    CONSTRAINT chk_subscriptions_status
        CHECK (status IN ('TRIAL', 'ACTIVE', 'PAUSED', 'CANCELLED', 'EXPIRED')),
    CONSTRAINT chk_subscriptions_reminder CHECK (reminder_days_before IN (1, 3, 7)),   -- BR-04
    -- BR-04: pengingat 7 hari tidak boleh untuk siklus mingguan.
    CONSTRAINT chk_subscriptions_weekly_reminder
        CHECK (NOT (billing_period = 'WEEKLY' AND reminder_days_before = 7)),
    CONSTRAINT chk_subscriptions_price_after_trial
        CHECK (price_after_trial_idr BETWEEN 1 AND 100000000),   -- BR-08
    -- BR-06: TRIAL wajib punya ketiga data trial. CHECK ini terpisah karena
    -- perbandingan dengan NULL di bawah bernilai UNKNOWN, dan UNKNOWN lolos CHECK.
    CONSTRAINT chk_subscriptions_trial_fields
        CHECK (status <> 'TRIAL' OR (trial_start_date IS NOT NULL
                                     AND trial_end_date IS NOT NULL
                                     AND price_after_trial_idr IS NOT NULL)),
    -- BR-06: harga TRIAL = harga setelah trial.
    CONSTRAINT chk_subscriptions_trial_price
        CHECK (status <> 'TRIAL' OR price_idr = price_after_trial_idr),
    CONSTRAINT chk_subscriptions_trial_range CHECK (trial_end_date >= trial_start_date),
    CONSTRAINT chk_subscriptions_version     CHECK (version >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
