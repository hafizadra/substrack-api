package com.hafizadra.substrack.api.schema;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Isi V2__seed.sql harus sama persis dengan seed Drift di aplikasi
 * (lib/data/database/seed_data.dart, urutan insert di AppDatabase._insertSeed),
 * karena categoryId dan catalogServiceId dikirim apa adanya saat sinkronisasi.
 * Daftar di bawah disalin dari file itu; kalau seed aplikasi berubah, test ini
 * dan migrasi baru harus ikut diperbarui.
 */
@SpringBootTest
@Transactional
class SeedDataTest {

    record Kategori(long id, String name, String icon, String color) {
    }

    record Katalog(long id, String name, long categoryId) {
    }

    private static final List<Kategori> KATEGORI = List.of(
        new Kategori(1, "Hiburan", "movie", "#E11D48"),
        new Kategori(2, "Musik", "music_note", "#16A34A"),
        new Kategori(3, "Produktivitas", "work", "#2563EB"),
        new Kategori(4, "Penyimpanan Cloud", "cloud", "#0891B2"),
        new Kategori(5, "Pendidikan", "school", "#F59E0B"),
        new Kategori(6, "Lainnya", "category", "#6B7280"));

    private static final List<Katalog> KATALOG = List.of(
        new Katalog(1, "Netflix", 1),
        new Katalog(2, "Disney+ Hotstar", 1),
        new Katalog(3, "Prime Video", 1),
        new Katalog(4, "Vidio", 1),
        new Katalog(5, "Viu", 1),
        new Katalog(6, "WeTV", 1),
        new Katalog(7, "iQIYI", 1),
        new Katalog(8, "HBO GO", 1),
        new Katalog(9, "Spotify", 2),
        new Katalog(10, "YouTube Premium", 2),
        new Katalog(11, "Apple Music", 2),
        new Katalog(12, "Joox", 2),
        new Katalog(13, "YouTube Music", 2),
        new Katalog(14, "Microsoft 365", 3),
        new Katalog(15, "Notion", 3),
        new Katalog(16, "Canva Pro", 3),
        new Katalog(17, "ChatGPT Plus", 3),
        new Katalog(18, "Adobe Creative Cloud", 3),
        new Katalog(19, "Google One", 4),
        new Katalog(20, "iCloud+", 4),
        new Katalog(21, "Dropbox", 4),
        new Katalog(22, "Duolingo Super", 5),
        new Katalog(23, "Coursera Plus", 5),
        new Katalog(24, "Ruangguru", 5),
        new Katalog(25, "Xbox Game Pass", 6));

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    private int jumlah(String sql) {
        return jdbc.queryForObject(sql, Map.of(), Integer.class);
    }

    @Test
    void jumlahSeedSesuai() {
        assertThat(jumlah("SELECT COUNT(*) FROM categories")).isEqualTo(6);
        assertThat(jumlah("SELECT COUNT(*) FROM catalog_services")).isEqualTo(25);
    }

    /** US-02 AC5: kategori bawaan. */
    @Test
    void kategoriSamaPersisDenganSeedDrift() {
        List<Kategori> actual = jdbc.query("SELECT id, name, icon, color FROM categories ORDER BY id",
            (rs, i) -> new Kategori(rs.getLong("id"), rs.getString("name"),
                rs.getString("icon"), rs.getString("color")));
        assertThat(actual).containsExactlyElementsOf(KATEGORI);
    }

    /** US-03: katalog layanan populer. */
    @Test
    void katalogSamaPersisDenganSeedDrift() {
        List<Katalog> actual = jdbc.query(
            "SELECT id, name, category_id FROM catalog_services ORDER BY id",
            (rs, i) -> new Katalog(rs.getLong("id"), rs.getString("name"), rs.getLong("category_id")));
        assertThat(actual).containsExactlyElementsOf(KATALOG);
    }

    @Test
    void katalogSeedAktifTanpaLogoDanTautanBatal() {
        assertThat(jumlah("""
            SELECT COUNT(*) FROM catalog_services
            WHERE is_active = TRUE AND logo_asset IS NULL AND cancellation_url IS NULL
            """)).isEqualTo(25);
    }

    /** ID eksplisit di seed tidak boleh membuat AUTO_INCREMENT bertabrakan. */
    @Test
    void kategoriBaruMendapatIdSetelahSeed() {
        long id = SchemaRows.insert(jdbc, "categories", SchemaRows.category("Kategori Baru"));
        assertThat(id).isGreaterThan(6);
    }

    /** P.1.1: V3__profil.sql ditambahkan; daftar tetap diperiksa persis, berurutan. */
    @Test
    void migrasiV1SampaiV3TercatatSukses() {
        List<String> versions = jdbc.queryForList(
            "SELECT version FROM flyway_schema_history WHERE success = 1 ORDER BY installed_rank",
            Map.of(), String.class);
        assertThat(versions).containsExactly("1", "2", "3");
    }
}
