package com.hafizadra.substrack.api.schema;

import static com.hafizadra.substrack.api.schema.SchemaRows.assertRejectedBy;
import static com.hafizadra.substrack.api.schema.SchemaRows.insert;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Foreign key (aksi ON DELETE) dan UNIQUE di V1__init.sql. Semua data di-rollback.
 */
@SpringBootTest
@Transactional
class SchemaKeyConstraintTest {

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    private long userA;
    private long userB;

    @BeforeEach
    void buatPengguna() {
        userA = SchemaRows.insertUser(jdbc, "a@contoh.com");
        userB = SchemaRows.insertUser(jdbc, "b@contoh.com");
    }

    private long langganan(long userId, String clientRef, Long categoryId, Long catalogId) {
        Map<String, Object> row = SchemaRows.activeSubscription(userId, clientRef);
        row.put("category_id", categoryId);
        row.put("catalog_service_id", catalogId);
        return insert(jdbc, "subscriptions", row);
    }

    private Long kolomLangganan(String column, long id) {
        return jdbc.queryForObject("SELECT " + column + " FROM subscriptions WHERE id = :id",
            Map.of("id", id), Long.class);
    }

    private int jumlah(String sql, Map<String, ?> params) {
        return jdbc.queryForObject(sql, params, Integer.class);
    }

    private int hapus(String table, long id) {
        return jdbc.update("DELETE FROM " + table + " WHERE id = :id", Map.of("id", id));
    }

    // ---------- RESTRICT ----------

    @Test
    void kategoriYangDipakaiKatalogTidakBisaDihapus() {
        assertRejectedBy(() -> hapus("categories", 1L), "fk_catalog_services_category");
        assertThat(jumlah("SELECT COUNT(*) FROM categories WHERE id = 1", Map.of())).isEqualTo(1);
    }

    @Test
    void restrictKatalogMenangAtasSetNullLangganan() {
        long sub = langganan(userA, "ref-1", 1L, null);

        assertRejectedBy(() -> hapus("categories", 1L), "fk_catalog_services_category");
        assertThat(kolomLangganan("category_id", sub)).isEqualTo(1L);
    }

    // ---------- SET NULL ----------

    /** Kategori dihapus → langganan menjadi "Tanpa Kategori", tidak ikut terhapus. */
    @Test
    void hapusKategoriMengosongkanKategoriLangganan() {
        long category = insert(jdbc, "categories", SchemaRows.category("Kategori Uji"));
        long sub = langganan(userA, "ref-1", category, null);

        assertThat(hapus("categories", category)).isEqualTo(1);

        assertThat(kolomLangganan("category_id", sub)).isNull();
        assertThat(kolomLangganan("id", sub)).isEqualTo(sub);
    }

    @Test
    void hapusKatalogMengosongkanKatalogLangganan() {
        long sub = langganan(userA, "ref-1", 1L, 1L);

        assertThat(hapus("catalog_services", 1L)).isEqualTo(1);

        assertThat(kolomLangganan("catalog_service_id", sub)).isNull();
        assertThat(kolomLangganan("category_id", sub)).isEqualTo(1L);
    }

    // ---------- CASCADE ----------

    @Test
    void hapusPenggunaMenghapusSemuaLanggananNyaSaja() {
        langganan(userA, "ref-1", 1L, 1L);
        langganan(userA, "ref-2", null, null);
        langganan(userB, "ref-1", 1L, 1L);

        assertThat(hapus("users", userA)).isEqualTo(1);

        String count = "SELECT COUNT(*) FROM subscriptions WHERE user_id = :u";
        assertThat(jumlah(count, Map.of("u", userA))).isZero();
        assertThat(jumlah(count, Map.of("u", userB))).isEqualTo(1);
    }

    // ---------- FK ke baris yang tidak ada ----------

    @Test
    void langgananUntukPenggunaYangTidakAdaDitolak() {
        assertRejectedBy(() -> langganan(999_999L, "ref-1", null, null), "fk_subscriptions_user");
    }

    @Test
    void langgananDenganKategoriYangTidakAdaDitolak() {
        assertRejectedBy(() -> langganan(userA, "ref-1", 999_999L, null), "fk_subscriptions_category");
    }

    @Test
    void langgananDenganKatalogYangTidakAdaDitolak() {
        assertRejectedBy(() -> langganan(userA, "ref-1", null, 999_999L),
            "fk_subscriptions_catalog_service");
    }

    @Test
    void katalogDenganKategoriYangTidakAdaDitolak() {
        assertRejectedBy(
            () -> insert(jdbc, "catalog_services", SchemaRows.catalogService("Layanan Uji", 999_999L)),
            "fk_catalog_services_category");
    }

    // ---------- UNIQUE ----------

    @Test
    void emailGandaDitolak() {
        assertRejectedBy(() -> SchemaRows.insertUser(jdbc, "a@contoh.com"), "uk_users_email");
    }

    /** clientRef unik per pengguna, dasar POST aman diulang (B.1.7). */
    @Test
    void clientRefGandaUntukPenggunaSamaDitolak() {
        langganan(userA, "ref-sama", null, null);
        assertRejectedBy(() -> langganan(userA, "ref-sama", null, null),
            "uk_subscriptions_user_client_ref");
    }

    @Test
    void clientRefSamaUntukPenggunaLainDiterima() {
        langganan(userA, "ref-sama", null, null);
        assertThat(langganan(userB, "ref-sama", null, null)).isPositive();
    }

    @Test
    void namaKategoriGandaDitolak() {
        assertRejectedBy(() -> insert(jdbc, "categories", SchemaRows.category("Hiburan")),
            "uk_categories_name");
    }

    @Test
    void namaKatalogGandaDitolak() {
        assertRejectedBy(
            () -> insert(jdbc, "catalog_services", SchemaRows.catalogService("Netflix", 1L)),
            "uk_catalog_services_name");
    }
}
