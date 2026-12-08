package com.hafizadra.substrack.api.subscription;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;

/**
 * Baris langganan valid untuk test baca. Sebelum ada POST (B.1.7) data disiapkan
 * dengan INSERT langsung; sesudahnya pun test baca tetap memakai ini, supaya tidak
 * bergantung pada benar-tidaknya POST. Padanan SchemaRows di paket schema, yang
 * sengaja package-private.
 */
final class SubscriptionRows {

    static final Instant WAKTU = Instant.parse("2026-12-08T10:00:00.000Z");

    private SubscriptionRows() {
    }

    /** ACTIVE bulanan yang lolos semua CHECK. */
    static Map<String, Object> active(long userId, String clientRef) {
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
        row.put("created_at", Timestamp.from(WAKTU));
        row.put("updated_at", Timestamp.from(WAKTU));
        return row;
    }

    /** TRIAL: ketiga kolom trial terisi dan harga = harga setelah trial (BR-06). */
    static Map<String, Object> trial(long userId, String clientRef) {
        Map<String, Object> row = active(userId, clientRef);
        row.put("name", "Spotify");
        row.put("price_idr", 59_990);
        row.put("status", "TRIAL");
        row.put("billing_day", 31);
        row.put("next_payment_date", LocalDate.of(2026, 12, 31));
        row.put("trial_start_date", LocalDate.of(2026, 12, 1));
        row.put("trial_end_date", LocalDate.of(2026, 12, 31));
        row.put("price_after_trial_idr", 59_990);
        row.put("category_id", null);
        row.put("catalog_service_id", null);
        row.put("reminder_days_before", null);
        return row;
    }

    /** YEARLY wajib billing_month (BR-03). */
    static Map<String, Object> yearly(long userId, String clientRef) {
        Map<String, Object> row = active(userId, clientRef);
        row.put("name", "iCloud+");
        row.put("price_idr", 1_500_000);
        row.put("billing_period", "YEARLY");
        row.put("billing_day", 5);
        row.put("billing_month", 3);
        row.put("next_payment_date", LocalDate.of(2027, 3, 5));
        row.put("reminder_days_before", 7);
        row.put("is_converted", true);
        row.put("version", 4L);
        row.put("updated_at", Timestamp.from(Instant.parse("2026-12-08T11:30:15.123Z")));
        return row;
    }

    static long insert(NamedParameterJdbcTemplate jdbc, Map<String, Object> row) {
        String columns = String.join(", ", row.keySet());
        String values = ":" + String.join(", :", row.keySet());
        var keys = new GeneratedKeyHolder();
        jdbc.update("INSERT INTO subscriptions (" + columns + ") VALUES (" + values + ")",
            new MapSqlParameterSource(row), keys, new String[] {"id"});
        return keys.getKey().longValue();
    }

    /**
     * Bentuk JSON yang diharapkan untuk satu baris: kunci camelCase, tanggal
     * "YYYY-MM-DD", waktu ISO UTC, kolom null tetap ada, dan tanpa user_id.
     */
    static Map<String, Object> sebagaiJson(long id, Map<String, Object> row) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", id);
        row.forEach((kolom, nilai) -> {
            if (kolom.equals("user_id")) {
                return;
            }
            json.put(camelCase(kolom), switch (nilai) {
                case LocalDate tanggal -> tanggal.toString();
                case Timestamp waktu -> waktu.toInstant().toString();
                case null -> null;
                default -> nilai;
            });
        });
        return json;
    }

    private static String camelCase(String kolom) {
        StringBuilder hasil = new StringBuilder();
        boolean besar = false;
        for (char c : kolom.toCharArray()) {
            if (c == '_') {
                besar = true;
            } else {
                hasil.append(besar ? Character.toUpperCase(c) : c);
                besar = false;
            }
        }
        return hasil.toString();
    }
}
