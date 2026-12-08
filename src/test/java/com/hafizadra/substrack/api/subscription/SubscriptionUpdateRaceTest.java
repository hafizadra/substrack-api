package com.hafizadra.substrack.api.subscription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.hafizadra.substrack.api.common.FieldValidationException;

/**
 * Lapis kedua optimistic lock PUT (B.1.8): perubahan lain terjadi <em>di antara</em>
 * SELECT dan UPDATE, sehingga cek version manual sudah lolos. Tidak bisa dicapai lewat
 * MockMvc tanpa thread sungguhan, jadi {@link SubscriptionService#terapkan} dipanggil
 * langsung (sama seperti SubscriptionCreateFallbackTest memanggil simpan).
 *
 * <p>Perubahan "dari klien lain" dibuat dengan JDBC di transaksi test yang sama, setelah
 * entity dimuat. Hibernate tidak tahu perubahan itu, persis seperti PUT lain yang
 * di-commit lebih dulu; UPDATE ... WHERE version = ? lalu tidak mengenai baris apa pun.
 */
@SpringBootTest
@Transactional
class SubscriptionUpdateRaceTest {

    @Autowired
    private SubscriptionService service;

    @Autowired
    private SubscriptionRepository subscriptions;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    private long userId;

    @BeforeEach
    void buatPengguna() {
        Timestamp sekarang = Timestamp.from(Instant.now());
        jdbc.getJdbcTemplate().update(
            "INSERT INTO users (email, password_hash, role, created_at, updated_at) VALUES (?, ?, 'USER', ?, ?)",
            "balapan-b18@contoh.com", "$2a$10$bukanhashsungguhanbukanhashsungguhanbukanhashsungguh",
            sekarang, sekarang);
        userId = jdbc.getJdbcTemplate().queryForObject("SELECT id FROM users WHERE email = ?", Long.class,
            "balapan-b18@contoh.com");
    }

    /** ACTIVE bulanan yang valid dengan harga tertentu. */
    private static SubscriptionUpdateRequest isi(int harga, Long kategori, long version) {
        return new SubscriptionUpdateRequest("Netflix", harga, BillingPeriod.MONTHLY, 12, null,
            LocalDate.of(2026, 12, 12), SubscriptionStatus.ACTIVE, LocalDate.of(2026, 12, 8), kategori, null, 3,
            null, null, null, false, version);
    }

    private Subscription muat(long id) {
        return subscriptions.findByIdAndUserId(id, userId).orElseThrow();
    }

    private Map<String, Object> baris(long id) {
        return jdbc.getJdbcTemplate().queryForMap("SELECT * FROM subscriptions WHERE id = ?", id);
    }

    @Test
    void putLainYangMenangSebelumUpdateMembuat409() {
        long id = SubscriptionRows.insert(jdbc, SubscriptionRows.active(userId, "balapan"));
        Subscription dimuat = muat(id);

        // PUT lain menyimpan lebih dulu: version 0 → 1, harga 60.000.
        jdbc.getJdbcTemplate().update("UPDATE subscriptions SET price_idr = 60000, version = 1 WHERE id = ?", id);

        assertThat(catchThrowableOfType(SubscriptionConflictException.class,
            () -> service.terapkan(dimuat, 0, isi(70_000, 1L, 0)))).isNotNull();
        // Perubahan pemenang tidak tertimpa.
        assertThat(baris(id).get("price_idr")).isEqualTo(60_000);
        assertThat(baris(id).get("version")).isEqualTo(1L);
    }

    @Test
    void putLainDenganVersionDiAtas127JugaMembuat409() {
        Map<String, Object> row = SubscriptionRows.active(userId, "balapan-besar");
        row.put("version", 200L);
        long id = SubscriptionRows.insert(jdbc, row);
        Subscription dimuat = muat(id);

        jdbc.getJdbcTemplate().update("UPDATE subscriptions SET version = 201 WHERE id = ?", id);

        assertThat(catchThrowableOfType(SubscriptionConflictException.class,
            () -> service.terapkan(dimuat, 200, isi(70_000, 1L, 200)))).isNotNull();
    }

    @Test
    void barisDihapusSebelumUpdateMembuat409() {
        // DELETE dari perangkat lain menang; klien lalu memuat ulang dan mendapat 404.
        long id = SubscriptionRows.insert(jdbc, SubscriptionRows.active(userId, "dihapus"));
        Subscription dimuat = muat(id);

        jdbc.getJdbcTemplate().update("DELETE FROM subscriptions WHERE id = ?", id);

        assertThat(catchThrowableOfType(SubscriptionConflictException.class,
            () -> service.terapkan(dimuat, 0, isi(70_000, 1L, 0)))).isNotNull();
    }

    @Test
    void fkKategoriYangLolosValidasiMenjadiPesanKategori() {
        // Peta constraint B.1.7 juga dipakai PUT: fk_subscriptions_category → 400, bukan 500.
        long id = SubscriptionRows.insert(jdbc, SubscriptionRows.active(userId, "fk"));

        FieldValidationException e = catchThrowableOfType(FieldValidationException.class,
            () -> service.terapkan(muat(id), 0, isi(54_990, 999_999L, 0)));

        assertThat(e).isNotNull();
        assertThat(e.getErrors()).isEqualTo(Map.of("categoryId", SubscriptionRules.KATEGORI_TIDAK_ADA));
    }
}
