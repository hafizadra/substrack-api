package com.hafizadra.substrack.api.subscription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import com.hafizadra.substrack.api.common.FieldValidationException;
import com.hafizadra.substrack.api.common.UnauthorizedException;

/**
 * Jalur cadangan POST (B.1.7) yang tidak bisa dicapai lewat HTTP biasa, karena validasi
 * Service sudah menolak lebih dulu: INSERT yang kalah oleh POST kembar, CHECK/FK yang
 * menolak data yang lolos validasi, dan akun yang terhapus tepat sebelum INSERT.
 * {@link SubscriptionService#simpan} dipanggil langsung, melewati validasi.
 *
 * <p>Sengaja tanpa {@code @Transactional}: INSERT yang gagal harus benar-benar terjadi
 * di transaksinya sendiri, seperti di server sungguhan. Data dibersihkan di
 * {@link #hapusPengguna()} (langganan ikut terhapus lewat ON DELETE CASCADE).
 */
@SpringBootTest
class SubscriptionCreateFallbackTest {

    private static final String EMAIL = "cadangan-b17@contoh.com";

    @Autowired
    private SubscriptionService service;

    @Autowired
    private JdbcTemplate jdbc;

    private long userId;

    @BeforeEach
    void buatPengguna() {
        hapusPengguna();
        Timestamp sekarang = Timestamp.from(Instant.now());
        jdbc.update("INSERT INTO users (email, password_hash, role, created_at, updated_at) VALUES (?, ?, 'USER', ?, ?)",
            EMAIL, "$2a$10$bukanhashsungguhanbukanhashsungguhanbukanhashsungguh", sekarang, sekarang);
        userId = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, EMAIL);
    }

    @AfterEach
    void hapusPengguna() {
        jdbc.update("DELETE FROM users WHERE email = ?", EMAIL);
    }

    /** ACTIVE bulanan yang valid; parameter mengganti kolom yang diuji. */
    private static SubscriptionCreateRequest request(String name, int harga, BillingPeriod siklus,
            Integer pengingat, Long kategori, Integer hargaSetelahTrial) {
        return new SubscriptionCreateRequest(null, name, harga, siklus, 12, null, LocalDate.of(2026, 12, 12),
            SubscriptionStatus.ACTIVE, LocalDate.of(2026, 12, 8), kategori, null, pengingat, null, null,
            hargaSetelahTrial, false);
    }

    private static SubscriptionCreateRequest valid(String name) {
        return request(name, 54_990, BillingPeriod.MONTHLY, 3, 1L, null);
    }

    private int jumlah() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM subscriptions WHERE user_id = ?", Integer.class, userId);
    }

    // ---------- POST kembar ----------

    @Test
    void insertYangKalahOlehPostKembarMengembalikanPemenang() {
        // Dua POST dengan clientRef sama lolos pencarian bersamaan; yang kalah ditolak
        // uk_subscriptions_user_client_ref lalu menjawab seperti POST ulang biasa.
        SubscriptionService.HasilBuat pemenang = service.buat(userId,
            new SubscriptionCreateRequest("kembar", "Netflix", 54_990, BillingPeriod.MONTHLY, 12, null,
                LocalDate.of(2026, 12, 12), SubscriptionStatus.ACTIVE, LocalDate.of(2026, 12, 8), 1L, null, 3,
                null, null, null, false));

        SubscriptionService.HasilBuat kalah = service.simpan(userId, "kembar", valid("Isi lain"));

        assertThat(pemenang.baru()).isTrue();
        assertThat(kalah.baru()).isFalse();
        assertThat(kalah.langganan()).isEqualTo(pemenang.langganan());
        assertThat(jumlah()).isEqualTo(1);
    }

    // ---------- CHECK dan FK yang lolos validasi ----------

    @Test
    void checkHargaYangLolosValidasiMenjadiPesanBr08() {
        // BR-08: chk_subscriptions_price, bukan 500.
        assertDitolakDiKolom(request("Netflix", 0, BillingPeriod.MONTHLY, 3, 1L, null),
            "priceIdr", SubscriptionRules.HARGA_RENTANG);
    }

    @Test
    void checkHargaSetelahTrialTidakTertukarDenganCheckHarga() {
        // BR-08: nama chk_subscriptions_price_after_trial diawali chk_subscriptions_price;
        // pencocokan nama harus utuh supaya kolomnya tidak tertukar.
        assertDitolakDiKolom(request("Netflix", 54_990, BillingPeriod.MONTHLY, 3, 1L, 0),
            "priceAfterTrialIdr", SubscriptionRules.HARGA_SETELAH_TRIAL_RENTANG);
    }

    @Test
    void checkPengingatMingguanYangLolosValidasiMenjadiPesanBr04() {
        // BR-04: chk_subscriptions_weekly_reminder.
        assertDitolakDiKolom(request("Netflix", 54_990, BillingPeriod.WEEKLY, 7, 1L, null),
            "reminderDaysBefore", SubscriptionRules.PENGINGAT_MINGGUAN);
    }

    @Test
    void fkKategoriYangLolosValidasiMenjadiPesanKategori() {
        assertDitolakDiKolom(request("Netflix", 54_990, BillingPeriod.MONTHLY, 3, 999_999L, null),
            "categoryId", SubscriptionRules.KATEGORI_TIDAK_ADA);
    }

    private void assertDitolakDiKolom(SubscriptionCreateRequest request, String kolom, String pesan) {
        FieldValidationException e = catchThrowableOfType(FieldValidationException.class,
            () -> service.simpan(userId, "ref-cadangan", request));

        assertThat(e).as("seharusnya FieldValidationException").isNotNull();
        assertThat(e.getErrors()).isEqualTo(Map.of(kolom, pesan));
        assertThat(jumlah()).isZero();
    }

    @Test
    void akunTerhapusSebelumInsertDijawab401() {
        // Keputusan B.1.6: fk_subscriptions_user tidak boleh menjadi 500.
        hapusPengguna();

        assertThat(catchThrowableOfType(UnauthorizedException.class,
            () -> service.simpan(userId, "ref-yatim", valid("Netflix")))).isNotNull();
    }

    // ---------- kelengkapan peta constraint ----------

    @Test
    void setiapCheckDanFkLanggananPunyaPesan() throws IOException {
        // Constraint baru di V1 yang lupa dipetakan akan berakhir 500; test ini menangkapnya.
        String sql = new ClassPathResource("db/migration/V1__init.sql").getContentAsString(StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("CONSTRAINT\\s+((?:chk|fk)_subscriptions_\\w+)").matcher(sql);
        Set<String> diSkema = m.results().map(r -> r.group(1)).collect(Collectors.toSet());

        // version bukan dari klien; fk_subscriptions_user diterjemahkan menjadi 401 di Service.
        diSkema.remove("chk_subscriptions_version");
        diSkema.remove(SubscriptionConstraints.FK_PENGGUNA);

        assertThat(SubscriptionConstraints.KE_KOLOM.keySet()).isEqualTo(diSkema);
    }
}
