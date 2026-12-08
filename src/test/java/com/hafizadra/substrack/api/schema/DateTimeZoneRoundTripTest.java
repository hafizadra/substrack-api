package com.hafizadra.substrack.api.schema;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.TimeZone;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tanggal tidak boleh bergeser walaupun zona waktu JVM jauh dari UTC
 * (AGENTS.md: DATE "2026-12-12" dibaca kembali persis "2026-12-12").
 * Zona JVM diubah sementara dan selalu dikembalikan di {@link #kembalikanZona()}.
 */
@SpringBootTest
@Transactional
class DateTimeZoneRoundTripTest {

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    private TimeZone zonaAsli;
    private long userId;

    @BeforeEach
    void simpanZona() {
        zonaAsli = TimeZone.getDefault();
        userId = SchemaRows.insertUser(jdbc, "zona@contoh.com");
    }

    @AfterEach
    void kembalikanZona() {
        TimeZone.setDefault(zonaAsli);
    }

    private long simpanLangganan(Map<String, Object> row) {
        return SchemaRows.insert(jdbc, "subscriptions", row);
    }

    private <T> T baca(String expression, long id, Class<T> type) {
        return jdbc.queryForObject("SELECT " + expression + " FROM subscriptions WHERE id = :id",
            Map.of("id", id), type);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Pacific/Kiritimati", "Pacific/Pago_Pago", "Asia/Jakarta"})
    void tanggalTagihanTidakBergeserDiZonaManaPun(String zone) {
        TimeZone.setDefault(TimeZone.getTimeZone(zone));
        Map<String, Object> row = SchemaRows.activeSubscription(userId, "ref-" + zone);
        row.put("next_payment_date", LocalDate.of(2026, 12, 12));

        long id = simpanLangganan(row);

        assertThat(baca("DATE_FORMAT(next_payment_date, '%Y-%m-%d')", id, String.class))
            .isEqualTo("2026-12-12");
        assertThat(baca("next_payment_date", id, LocalDate.class))
            .isEqualTo(LocalDate.of(2026, 12, 12));
    }

    /** Zona global server MySQL bukan UTC; sesi aplikasi harus tetap dipaksa UTC. */
    @Test
    void sesiDatabaseBerjalanDiUtc() {
        String zone = jdbc.queryForObject("SELECT @@session.time_zone", Map.of(), String.class);
        assertThat(zone).isEqualTo("+00:00");
    }

    /** Waktu disimpan sebagai UTC dengan milidetik, apa pun zona JVM-nya. */
    @Test
    void waktuDisimpanSebagaiUtcDenganMilidetik() {
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"));
        Instant instant = Instant.parse("2026-12-12T23:30:00.123Z");
        Map<String, Object> row = SchemaRows.activeSubscription(userId, "ref-waktu");
        row.put("created_at", Timestamp.from(instant));

        long id = simpanLangganan(row);

        assertThat(baca("DATE_FORMAT(created_at, '%Y-%m-%d %H:%i:%s.%f')", id, String.class))
            .isEqualTo("2026-12-12 23:30:00.123000");
        assertThat(baca("created_at", id, Timestamp.class).toInstant()).isEqualTo(instant);
    }
}
