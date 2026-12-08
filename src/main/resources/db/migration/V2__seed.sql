-- V2: data awal, sama persis dengan seed Drift di aplikasi
-- (lib/data/database/seed_data.dart). ID ditulis eksplisit dan mengikuti urutan
-- insert di AppDatabase._insertSeed, supaya categoryId/catalogServiceId di HP
-- dan di server menunjuk baris yang sama.

INSERT INTO categories (id, name, icon, color) VALUES
    (1, 'Hiburan',           'movie',      '#E11D48'),
    (2, 'Musik',             'music_note', '#16A34A'),
    (3, 'Produktivitas',     'work',       '#2563EB'),
    (4, 'Penyimpanan Cloud', 'cloud',      '#0891B2'),
    (5, 'Pendidikan',        'school',     '#F59E0B'),
    (6, 'Lainnya',           'category',   '#6B7280');

-- logo_asset dan cancellation_url NULL, is_active TRUE (sama dengan Drift).
INSERT INTO catalog_services (id, name, category_id) VALUES
    ( 1, 'Netflix',              1),
    ( 2, 'Disney+ Hotstar',      1),
    ( 3, 'Prime Video',          1),
    ( 4, 'Vidio',                1),
    ( 5, 'Viu',                  1),
    ( 6, 'WeTV',                 1),
    ( 7, 'iQIYI',                1),
    ( 8, 'HBO GO',               1),
    ( 9, 'Spotify',              2),
    (10, 'YouTube Premium',      2),
    (11, 'Apple Music',          2),
    (12, 'Joox',                 2),
    (13, 'YouTube Music',        2),
    (14, 'Microsoft 365',        3),
    (15, 'Notion',               3),
    (16, 'Canva Pro',            3),
    (17, 'ChatGPT Plus',         3),
    (18, 'Adobe Creative Cloud', 3),
    (19, 'Google One',           4),
    (20, 'iCloud+',              4),
    (21, 'Dropbox',              4),
    (22, 'Duolingo Super',       5),
    (23, 'Coursera Plus',        5),
    (24, 'Ruangguru',            5),
    (25, 'Xbox Game Pass',       6);
