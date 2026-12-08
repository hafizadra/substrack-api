package com.hafizadra.substrack.api.subscription;

import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.dao.DataIntegrityViolationException;

/**
 * Nama constraint tabel {@code subscriptions} (V1__init.sql) dan artinya bagi klien.
 *
 * <p>Service sudah memeriksa semua aturan sebelum INSERT, jadi pelanggaran CHECK atau FK
 * seharusnya tidak pernah terjadi. Bila tetap terjadi (celah di validasi), peta ini
 * mengubahnya menjadi 400 dengan kolom dan pesan yang sama seperti validasi Service,
 * bukan 500 tanpa pesan. {@code chk_subscriptions_version} sengaja tidak ada: nilainya
 * tidak berasal dari klien, jadi pelanggarannya memang kesalahan server.
 */
final class SubscriptionConstraints {

    static final String UNIK_CLIENT_REF = "uk_subscriptions_user_client_ref";
    static final String FK_PENGGUNA = "fk_subscriptions_user";

    record Pelanggaran(String kolom, String pesan) {
    }

    static final Map<String, Pelanggaran> KE_KOLOM = Map.ofEntries(
        Map.entry("chk_subscriptions_client_ref", new Pelanggaran("clientRef", SubscriptionRules.CLIENT_REF_FORMAT)),
        Map.entry("chk_subscriptions_name", new Pelanggaran("name", SubscriptionRules.NAMA_WAJIB)),
        Map.entry("chk_subscriptions_price", new Pelanggaran("priceIdr", SubscriptionRules.HARGA_RENTANG)),
        Map.entry("chk_subscriptions_billing_period", new Pelanggaran("billingPeriod", SubscriptionRules.SIKLUS_WAJIB)),
        Map.entry("chk_subscriptions_billing_day",
            new Pelanggaran("billingDay", SubscriptionRules.TANGGAL_TAGIHAN_RENTANG)),
        Map.entry("chk_subscriptions_billing_month",
            new Pelanggaran("billingMonth", SubscriptionRules.BULAN_TAGIHAN_RENTANG)),
        // CHECK ini menolak kedua arah; pesan dipilih untuk arah yang lebih umum (YEARLY tanpa bulan).
        Map.entry("chk_subscriptions_yearly_month",
            new Pelanggaran("billingMonth", SubscriptionRules.BULAN_TAGIHAN_WAJIB_TAHUNAN)),
        Map.entry("chk_subscriptions_status", new Pelanggaran("status", SubscriptionRules.STATUS_WAJIB)),
        Map.entry("chk_subscriptions_reminder",
            new Pelanggaran("reminderDaysBefore", SubscriptionRules.PENGINGAT_PILIHAN)),
        Map.entry("chk_subscriptions_weekly_reminder",
            new Pelanggaran("reminderDaysBefore", SubscriptionRules.PENGINGAT_MINGGUAN)),
        Map.entry("chk_subscriptions_price_after_trial",
            new Pelanggaran("priceAfterTrialIdr", SubscriptionRules.HARGA_SETELAH_TRIAL_RENTANG)),
        Map.entry("chk_subscriptions_trial_fields",
            new Pelanggaran("trialStartDate", SubscriptionRules.TRIAL_MULAI_WAJIB)),
        Map.entry("chk_subscriptions_trial_price", new Pelanggaran("priceIdr", SubscriptionRules.TRIAL_HARGA_SAMA)),
        Map.entry("chk_subscriptions_trial_range", new Pelanggaran("trialEndDate", SubscriptionRules.TRIAL_RENTANG)),
        Map.entry("fk_subscriptions_category", new Pelanggaran("categoryId", SubscriptionRules.KATEGORI_TIDAK_ADA)),
        Map.entry("fk_subscriptions_catalog_service",
            new Pelanggaran("catalogServiceId", SubscriptionRules.KATALOG_TIDAK_ADA)));

    private SubscriptionConstraints() {
    }

    /**
     * Apakah pesan MySQL menyebut constraint ini. Namanya dicocokkan utuh di antara tanda
     * kutip, supaya {@code chk_subscriptions_price} tidak ikut cocok dengan
     * {@code chk_subscriptions_price_after_trial}.
     */
    static boolean menyebut(DataIntegrityViolationException e, String constraint) {
        String message = e.getMostSpecificCause().getMessage();
        return message != null
            && Pattern.compile("[`'.]" + Pattern.quote(constraint) + "[`']").matcher(message).find();
    }

    /** Kolom dan pesan untuk constraint yang dikenal; kosong untuk yang lain. */
    static Optional<Map.Entry<String, Pelanggaran>> kenali(DataIntegrityViolationException e) {
        return KE_KOLOM.entrySet().stream()
            .filter(entry -> menyebut(e, entry.getKey()))
            .findFirst();
    }
}
