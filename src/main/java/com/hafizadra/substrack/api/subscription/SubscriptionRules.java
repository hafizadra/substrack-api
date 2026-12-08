package com.hafizadra.substrack.api.subscription;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Aturan langganan yang melibatkan lebih dari satu kolom (BR-03, BR-04, BR-06, US-12 AC5).
 * Aturan satu kolom (wajib diisi, rentang angka) sudah dijaga anotasi di
 * {@link SubscriptionCreateRequest} dan {@link SubscriptionUpdateRequest}, dan dicek lebih
 * dulu oleh {@code @Valid}, jadi di sini kolom wajib dijamin tidak null.
 *
 * <p>Semua pesan validasi langganan dikumpulkan sebagai konstanta di sini supaya anotasi,
 * Service, dan {@link SubscriptionConstraints} (cadangan bila CHECK di tabel yang menolak)
 * memakai teks yang persis sama. Dipakai ulang oleh PUT di B.1.8.
 */
final class SubscriptionRules {

    static final String NAMA_WAJIB = "Nama wajib diisi";
    static final String NAMA_PANJANG = "Nama maksimal 100 karakter";
    static final String HARGA_WAJIB = "Biaya wajib diisi";
    static final String HARGA_RENTANG = "Biaya harus antara Rp1 dan Rp100.000.000.";
    static final String HARGA_SETELAH_TRIAL_RENTANG = "Harga setelah trial harus antara Rp1 dan Rp100.000.000.";
    static final String SIKLUS_WAJIB = "Siklus tagihan wajib diisi";
    static final String TANGGAL_TAGIHAN_WAJIB = "Tanggal tagihan wajib diisi";
    static final String TANGGAL_TAGIHAN_RENTANG = "Tanggal tagihan harus antara 1 dan 31.";
    static final String BULAN_TAGIHAN_RENTANG = "Bulan tagihan harus antara 1 dan 12.";
    static final String BULAN_TAGIHAN_WAJIB_TAHUNAN = "Bulan tagihan wajib diisi untuk siklus tahunan.";
    static final String BULAN_TAGIHAN_HANYA_TAHUNAN = "Bulan tagihan hanya untuk siklus tahunan.";
    static final String TAGIHAN_BERIKUTNYA_WAJIB = "Tanggal tagihan berikutnya wajib diisi";
    static final String STATUS_WAJIB = "Status wajib diisi";
    static final String TANGGAL_STATUS_WAJIB = "Tanggal perubahan status wajib diisi";
    static final String PENGINGAT_PILIHAN = "Pengingat hanya boleh 1, 3, atau 7 hari sebelum, atau dimatikan.";
    static final String PENGINGAT_MINGGUAN = "Untuk siklus mingguan, pengingat hanya boleh 1 atau 3 hari sebelum.";
    static final String TRIAL_MULAI_WAJIB = "Tanggal mulai trial wajib diisi untuk free trial.";
    static final String TRIAL_BERAKHIR_WAJIB = "Tanggal berakhir trial wajib diisi untuk free trial.";
    static final String TRIAL_HARGA_WAJIB = "Harga setelah trial wajib diisi untuk free trial.";
    static final String TRIAL_HARGA_SAMA = "Untuk free trial, biaya harus sama dengan harga setelah trial.";
    static final String TRIAL_RENTANG = "Tanggal berakhir trial tidak boleh sebelum tanggal mulai.";
    static final String KATEGORI_TIDAK_ADA = "Kategori tidak ditemukan.";
    static final String KATALOG_TIDAK_ADA = "Layanan katalog tidak ditemukan.";
    static final String CLIENT_REF_FORMAT =
        "clientRef hanya boleh huruf, angka, '-' dan '_', maksimal 64 karakter.";
    static final String VERSI_WAJIB = "Versi wajib diisi";
    static final String VERSI_RENTANG = "Versi tidak boleh negatif.";

    /** BR-04: sama dengan {@code ReminderPlanner.allowedDays} di aplikasi. */
    private static final Set<Integer> PILIHAN_PENGINGAT = Set.of(1, 3, 7);

    private SubscriptionRules() {
    }

    /**
     * Pelanggaran aturan antarkolom, satu pesan per kolom (pelanggaran pertama yang
     * ditemukan). Kosong bila semuanya terpenuhi.
     */
    static Map<String, String> periksa(DataLangganan r) {
        Map<String, String> errors = new LinkedHashMap<>();

        // BR-03: bulan tagihan hanya bermakna untuk YEARLY. Siklus lain ditolak, bukan
        // dikosongkan diam-diam, supaya klien tahu datanya tidak tersimpan apa adanya.
        boolean tahunan = r.billingPeriod() == BillingPeriod.YEARLY;
        if (tahunan && r.billingMonth() == null) {
            errors.put("billingMonth", BULAN_TAGIHAN_WAJIB_TAHUNAN);
        } else if (!tahunan && r.billingMonth() != null) {
            errors.put("billingMonth", BULAN_TAGIHAN_HANYA_TAHUNAN);
        }

        // BR-04: null = pengingat mati. Jumlah hari harus lebih kecil dari panjang siklus.
        Integer pengingat = r.reminderDaysBefore();
        if (pengingat != null && !PILIHAN_PENGINGAT.contains(pengingat)) {
            errors.put("reminderDaysBefore", PENGINGAT_PILIHAN);
        } else if (pengingat != null && pengingat == 7 && r.billingPeriod() == BillingPeriod.WEEKLY) {
            errors.put("reminderDaysBefore", PENGINGAT_MINGGUAN);
        }

        // BR-06: TRIAL wajib punya ketiga data trial, dan biayanya = harga setelah trial.
        // Status lain boleh membawa data trial (trial yang sudah dikonversi atau dibatalkan).
        if (r.status() == SubscriptionStatus.TRIAL) {
            if (r.trialStartDate() == null) {
                errors.put("trialStartDate", TRIAL_MULAI_WAJIB);
            }
            if (r.trialEndDate() == null) {
                errors.put("trialEndDate", TRIAL_BERAKHIR_WAJIB);
            }
            if (r.priceAfterTrialIdr() == null) {
                errors.put("priceAfterTrialIdr", TRIAL_HARGA_WAJIB);
            } else if (!r.priceAfterTrialIdr().equals(r.priceIdr())) {
                errors.put("priceIdr", TRIAL_HARGA_SAMA);
            }
        }

        // US-12 AC5: berlaku untuk semua status, sama seperti chk_subscriptions_trial_range.
        // Tanggal yang sama diterima (trial satu hari).
        if (r.trialStartDate() != null && r.trialEndDate() != null
                && r.trialEndDate().isBefore(r.trialStartDate())) {
            errors.putIfAbsent("trialEndDate", TRIAL_RENTANG);
        }
        return errors;
    }
}
