package com.hafizadra.substrack.api.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;

/**
 * Pembuat baris valid untuk test skema. Setiap test mengambil baris valid lalu
 * mengubah satu kolom saja, sehingga penolakan pasti berasal dari kolom itu.
 */
final class SchemaRows {

    static final Timestamp WAKTU = Timestamp.from(Instant.parse("2026-12-08T10:00:00.000Z"));

    private SchemaRows() {
    }

    static Map<String, Object> user(String email) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("email", email);
        // Bukan hash sungguhan; skema hanya peduli kolomnya terisi.
        row.put("password_hash", "$2a$10$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ01234");
        row.put("role", "USER");
        row.put("created_at", WAKTU);
        row.put("updated_at", WAKTU);
        return row;
    }

    static Map<String, Object> category(String name) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("name", name);
        row.put("icon", "star");
        row.put("color", "#4F46E5");
        return row;
    }

    static Map<String, Object> catalogService(String name, long categoryId) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("name", name);
        row.put("category_id", categoryId);
        return row;
    }

    /** Langganan ACTIVE bulanan yang lolos semua CHECK. */
    static Map<String, Object> activeSubscription(long userId, String clientRef) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("user_id", userId);
        row.put("client_ref", clientRef);
        row.put("name", "Netflix");
        row.put("price_idr", 54_990);
        row.put("billing_period", "MONTHLY");
        row.put("billing_day", 12);
        row.put("billing_month", null);
        row.put("next_payment_date", LocalDate.of(2026, 12, 12));
        row.put("status", "ACTIVE");
        row.put("status_changed_at", LocalDate.of(2026, 12, 8));
        row.put("category_id", 1L);
        row.put("catalog_service_id", 1L);
        row.put("reminder_days_before", 3);
        row.put("trial_start_date", null);
        row.put("trial_end_date", null);
        row.put("price_after_trial_idr", null);
        row.put("is_converted", false);
        row.put("version", 0L);
        row.put("created_at", WAKTU);
        row.put("updated_at", WAKTU);
        return row;
    }

    /** Langganan TRIAL yang lolos semua CHECK (BR-06). */
    static Map<String, Object> trialSubscription(long userId, String clientRef) {
        Map<String, Object> row = activeSubscription(userId, clientRef);
        row.put("status", "TRIAL");
        row.put("trial_start_date", LocalDate.of(2026, 12, 1));
        row.put("trial_end_date", LocalDate.of(2026, 12, 31));
        row.put("next_payment_date", LocalDate.of(2026, 12, 31));
        row.put("billing_day", 31);
        row.put("price_after_trial_idr", 54_990);
        return row;
    }

    /** INSERT satu baris dan mengembalikan id yang dibuat AUTO_INCREMENT. */
    static long insert(NamedParameterJdbcTemplate jdbc, String table, Map<String, Object> row) {
        String columns = String.join(", ", row.keySet());
        String values = ":" + String.join(", :", row.keySet());
        var keys = new GeneratedKeyHolder();
        jdbc.update("INSERT INTO " + table + " (" + columns + ") VALUES (" + values + ")",
            new MapSqlParameterSource(row), keys, new String[] {"id"});
        return keys.getKey().longValue();
    }

    static long insertUser(NamedParameterJdbcTemplate jdbc, String email) {
        return insert(jdbc, "users", user(email));
    }

    /**
     * Memastikan aksi ditolak database oleh constraint bernama {@code name}.
     * Nama dicocokkan utuh (diapit tanda kutip/backtick) supaya
     * chk_subscriptions_price tidak tertukar dengan chk_subscriptions_price_after_trial.
     */
    static void assertRejectedBy(Runnable action, String name) {
        Throwable thrown = catchThrowable(action::run);
        assertThat(thrown)
            .as("seharusnya ditolak oleh %s", name)
            .isInstanceOf(DataAccessException.class);
        String message = ((DataAccessException) thrown).getMostSpecificCause().getMessage();
        Pattern exactName = Pattern.compile("[`'.]" + Pattern.quote(name) + "[`']");
        assertThat(exactName.matcher(message).find())
            .as("pesan MySQL harus menyebut %s, tetapi: %s", name, message)
            .isTrue();
    }
}
