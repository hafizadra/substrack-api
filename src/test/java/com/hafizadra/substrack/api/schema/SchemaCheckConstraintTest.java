package com.hafizadra.substrack.api.schema;

import static com.hafizadra.substrack.api.schema.SchemaRows.assertRejectedBy;
import static com.hafizadra.substrack.api.schema.SchemaRows.insert;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Setiap CHECK di V1__init.sql dilanggar satu per satu dengan INSERT langsung,
 * melewati Service. Ini lapis kedua penegakan aturan (AGENTS.md: aturan
 * sederhana ditegakkan di Service dan di tabel). Semua data di-rollback.
 */
@SpringBootTest
@Transactional
class SchemaCheckConstraintTest {

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    private long userId;

    @BeforeEach
    void buatPemilik() {
        userId = SchemaRows.insertUser(jdbc, "pemilik@contoh.com");
    }

    private Map<String, Object> langgananDengan(String column, Object value) {
        Map<String, Object> row = SchemaRows.activeSubscription(userId, "ref-uji");
        row.put(column, value);
        return row;
    }

    private Map<String, Object> trialDengan(String column, Object value) {
        Map<String, Object> row = SchemaRows.trialSubscription(userId, "ref-trial");
        row.put(column, value);
        return row;
    }

    private void ditolak(String table, Map<String, Object> row, String constraint) {
        assertRejectedBy(() -> insert(jdbc, table, row), constraint);
    }

    private void diterima(String table, Map<String, Object> row) {
        assertThat(insert(jdbc, table, row)).isPositive();
    }

    // ---------- kontrol: baris valid lolos ----------

    @Test
    void barisLanggananValidDiterima() {
        diterima("subscriptions", SchemaRows.activeSubscription(userId, "ref-aktif"));
        diterima("subscriptions", SchemaRows.trialSubscription(userId, "ref-trial"));
    }

    // ---------- users (US-01) ----------

    @ParameterizedTest
    @ValueSource(strings = {"Budi@mail.com", " budi@mail.com", "budi@mail.com "})
    void emailHarusHurufKecilTanpaSpasiTepi(String email) {
        ditolak("users", SchemaRows.user(email), "chk_users_email_normalized");
    }

    @Test
    void emailTanpaAtDitolak() {
        ditolak("users", SchemaRows.user("budimail.com"), "chk_users_email_format");
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUPERUSER", "user"})
    void roleDiLuarDaftarDitolak(String role) {
        Map<String, Object> row = SchemaRows.user("role@contoh.com");
        row.put("role", role);
        ditolak("users", row, "chk_users_role");
    }

    // ---------- users.display_name (US-17, V3) ----------

    private Map<String, Object> penggunaDenganNama(String nama) {
        Map<String, Object> row = SchemaRows.user("nama@contoh.com");
        row.put("display_name", nama);
        return row;
    }

    /** Kosong, hanya spasi, dan spasi di tepi ditolak (collation NO PAD membedakan 'Budi '). */
    @ParameterizedTest
    @ValueSource(strings = {"", " ", " Budi", "Budi ", "  Budi  "})
    void namaTampilanKosongAtauBerspasiTepiDitolak(String nama) {
        ditolak("users", penggunaDenganNama(nama), "chk_users_display_name");
    }

    /**
     * 51 karakter sudah ditolak oleh panjang kolom VARCHAR(50) (strict mode: "Data too long
     * for column 'display_name'") sebelum CHECK dievaluasi. Batas atas di CHECK menjadi
     * pengaman cadangan bila kolom kelak diperlebar tanpa mengubah CHECK.
     */
    @Test
    void namaTampilan51KarakterDitolak() {
        ditolak("users", penggunaDenganNama("a".repeat(51)), "display_name");
    }

    @Test
    void namaTampilanNullDiterima() {
        diterima("users", penggunaDenganNama(null));
    }

    /** Batas 1 dan 50 karakter termasuk; apostrof, titik, dan emoji boleh (P2). */
    @ParameterizedTest
    @ValueSource(strings = {"B", "Hafiz Adra", "M. Hafiz", "Ma'ruf", "Budi 😀"})
    void namaTampilanSahDiterima(String nama) {
        diterima("users", penggunaDenganNama(nama));
    }

    @Test
    void namaTampilan50KarakterDiterima() {
        diterima("users", penggunaDenganNama("a".repeat(50)));
    }

    /**
     * V3 tidak mengisi kolom baru: baris yang dibuat tanpa menyebutnya (seperti semua baris
     * sebelum V3, termasuk akun demo) berisi NULL di keduanya (risiko R1).
     */
    @Test
    void kolomProfilBawaannyaNull() {
        Map<String, Object> kolom = jdbc.queryForMap(
            "SELECT display_name, password_changed_at FROM users WHERE id = :id", Map.of("id", userId));
        assertThat(kolom.get("display_name")).isNull();
        assertThat(kolom.get("password_changed_at")).isNull();
    }

    // ---------- categories ----------

    @Test
    void namaKategoriKosongDitolak() {
        ditolak("categories", SchemaRows.category("   "), "chk_categories_name");
    }

    @Test
    void ikonKategoriKosongDitolak() {
        Map<String, Object> row = SchemaRows.category("Uji Ikon");
        row.put("icon", "");
        ditolak("categories", row, "chk_categories_icon");
    }

    @ParameterizedTest
    @ValueSource(strings = {"#E11D4", "#GGGGGG", "E11D48"})
    void warnaKategoriBukanHexDitolak(String color) {
        Map<String, Object> row = SchemaRows.category("Uji Warna");
        row.put("color", color);
        ditolak("categories", row, "chk_categories_color");
    }

    // ---------- catalog_services ----------

    @Test
    void namaKatalogKosongDitolak() {
        ditolak("catalog_services", SchemaRows.catalogService("  ", 1L), "chk_catalog_services_name");
    }

    // ---------- subscriptions ----------

    @Test
    void clientRefKosongDitolak() {
        ditolak("subscriptions", langgananDengan("client_ref", "  "), "chk_subscriptions_client_ref");
    }

    @Test
    void namaLanggananKosongDitolak() {
        ditolak("subscriptions", langgananDengan("name", "   "), "chk_subscriptions_name");
    }

    /** BR-08: harga 1 sampai 100.000.000. */
    @ParameterizedTest
    @ValueSource(ints = {0, -1, 100_000_001})
    void hargaDiLuarBatasDitolak(int price) {
        ditolak("subscriptions", langgananDengan("price_idr", price), "chk_subscriptions_price");
    }

    /** BR-08: kedua ujung batas termasuk. */
    @ParameterizedTest
    @ValueSource(ints = {1, 100_000_000})
    void hargaDiBatasDiterima(int price) {
        diterima("subscriptions", langgananDengan("price_idr", price));
    }

    @ParameterizedTest
    @ValueSource(strings = {"DAILY", "monthly", "MONTHLY "})
    void siklusDiLuarDaftarDitolak(String period) {
        ditolak("subscriptions", langgananDengan("billing_period", period),
            "chk_subscriptions_billing_period");
    }

    /** BR-03: billingDay 1–31. */
    @ParameterizedTest
    @ValueSource(ints = {0, 32})
    void tanggalTagihanDiLuarBatasDitolak(int day) {
        ditolak("subscriptions", langgananDengan("billing_day", day), "chk_subscriptions_billing_day");
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 31})
    void tanggalTagihanDiBatasDiterima(int day) {
        diterima("subscriptions", langgananDengan("billing_day", day));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 13})
    void bulanTagihanDiLuarBatasDitolak(int month) {
        Map<String, Object> row = langgananDengan("billing_period", "YEARLY");
        row.put("billing_month", month);
        ditolak("subscriptions", row, "chk_subscriptions_billing_month");
    }

    /** BR-03: YEARLY wajib billingMonth. */
    @Test
    void tahunanTanpaBulanDitolak() {
        ditolak("subscriptions", langgananDengan("billing_period", "YEARLY"),
            "chk_subscriptions_yearly_month");
    }

    /** BR-03: billingMonth hanya untuk YEARLY. */
    @Test
    void bulananDenganBulanDitolak() {
        ditolak("subscriptions", langgananDengan("billing_month", 5), "chk_subscriptions_yearly_month");
    }

    @Test
    void tahunanDenganBulanDiterima() {
        Map<String, Object> row = langgananDengan("billing_period", "YEARLY");
        row.put("billing_month", 12);
        diterima("subscriptions", row);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ACTIVATED", "active", "ACTIVE "})
    void statusDiLuarDaftarDitolak(String status) {
        ditolak("subscriptions", langgananDengan("status", status), "chk_subscriptions_status");
    }

    /** BR-04: pilihan pengingat 1, 3, 7, atau mati. */
    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void hariPengingatDiLuarPilihanDitolak(int days) {
        ditolak("subscriptions", langgananDengan("reminder_days_before", days),
            "chk_subscriptions_reminder");
    }

    /** BR-04: NULL berarti pengingat mati. */
    @Test
    void pengingatMatiDiterima() {
        diterima("subscriptions", langgananDengan("reminder_days_before", null));
    }

    /** BR-04: WEEKLY hanya boleh 1 atau 3. */
    @Test
    void mingguanDenganPengingatTujuhHariDitolak() {
        Map<String, Object> row = langgananDengan("billing_period", "WEEKLY");
        row.put("reminder_days_before", 7);
        ditolak("subscriptions", row, "chk_subscriptions_weekly_reminder");
    }

    @Test
    void mingguanTigaHariDanBulananTujuhHariDiterima() {
        Map<String, Object> weekly = langgananDengan("billing_period", "WEEKLY");
        weekly.put("reminder_days_before", 3);
        diterima("subscriptions", weekly);

        Map<String, Object> monthly = SchemaRows.activeSubscription(userId, "ref-bulanan-7");
        monthly.put("reminder_days_before", 7);
        diterima("subscriptions", monthly);
    }

    /** BR-08 untuk harga setelah trial. */
    @Test
    void hargaSetelahTrialNolDitolak() {
        ditolak("subscriptions", langgananDengan("price_after_trial_idr", 0),
            "chk_subscriptions_price_after_trial");
    }

    /** BR-06: TRIAL menyimpan tanggal mulai, tanggal berakhir, dan harga setelah trial. */
    @ParameterizedTest
    @ValueSource(strings = {"trial_start_date", "trial_end_date", "price_after_trial_idr"})
    void trialTanpaDataTrialDitolak(String column) {
        ditolak("subscriptions", trialDengan(column, null), "chk_subscriptions_trial_fields");
    }

    /** BR-06: harga TRIAL disimpan sama dengan harga setelah trial. */
    @Test
    void trialDenganHargaBerbedaDitolak() {
        ditolak("subscriptions", trialDengan("price_idr", 10_000), "chk_subscriptions_trial_price");
    }

    @Test
    void trialBerakhirSebelumMulaiDitolak() {
        ditolak("subscriptions", trialDengan("trial_end_date", LocalDate.of(2026, 11, 30)),
            "chk_subscriptions_trial_range");
    }

    @Test
    void versiNegatifDitolak() {
        ditolak("subscriptions", langgananDengan("version", -1L), "chk_subscriptions_version");
    }
}
