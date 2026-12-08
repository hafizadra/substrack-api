package com.hafizadra.substrack.api.subscription;

import static com.hafizadra.substrack.api.subscription.SubscriptionRules.BULAN_TAGIHAN_RENTANG;
import static com.hafizadra.substrack.api.subscription.SubscriptionRules.HARGA_RENTANG;
import static com.hafizadra.substrack.api.subscription.SubscriptionRules.HARGA_SETELAH_TRIAL_RENTANG;
import static com.hafizadra.substrack.api.subscription.SubscriptionRules.HARGA_WAJIB;
import static com.hafizadra.substrack.api.subscription.SubscriptionRules.NAMA_PANJANG;
import static com.hafizadra.substrack.api.subscription.SubscriptionRules.NAMA_WAJIB;
import static com.hafizadra.substrack.api.subscription.SubscriptionRules.SIKLUS_WAJIB;
import static com.hafizadra.substrack.api.subscription.SubscriptionRules.STATUS_WAJIB;
import static com.hafizadra.substrack.api.subscription.SubscriptionRules.TAGIHAN_BERIKUTNYA_WAJIB;
import static com.hafizadra.substrack.api.subscription.SubscriptionRules.TANGGAL_STATUS_WAJIB;
import static com.hafizadra.substrack.api.subscription.SubscriptionRules.TANGGAL_TAGIHAN_RENTANG;
import static com.hafizadra.substrack.api.subscription.SubscriptionRules.TANGGAL_TAGIHAN_WAJIB;
import static com.hafizadra.substrack.api.subscription.SubscriptionRules.VERSI_RENTANG;
import static com.hafizadra.substrack.api.subscription.SubscriptionRules.VERSI_WAJIB;

import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body PUT /api/v1/subscriptions/{id} (B.1.8): isi lengkap langganan (bukan sebagian)
 * ditambah {@code version} yang terakhir dilihat klien. Kolom yang tidak dikirim terbaca
 * null, sama seperti POST.
 *
 * <p>Anotasi kolom data harus sama persis dengan {@link SubscriptionCreateRequest};
 * SubscriptionUpdateTest membandingkannya lewat refleksi. {@code clientRef}, {@code id},
 * {@code userId}, {@code createdAt}, dan {@code updatedAt} tidak ada di sini, jadi bila
 * klien mengirimnya (misalnya objek hasil GET dikirim balik apa adanya), Jackson
 * mengabaikannya dan nilainya tidak berubah.
 *
 * @param version nilai {@code version} dari GET terakhir; bila sudah tidak sama dengan
 *     yang tersimpan, PUT ditolak 409 (optimistic lock)
 */
public record SubscriptionUpdateRequest(
    @NotBlank(message = NAMA_WAJIB)
    @Size(max = 100, message = NAMA_PANJANG)
    String name,

    // BR-08
    @NotNull(message = HARGA_WAJIB)
    @Min(value = 1, message = HARGA_RENTANG)
    @Max(value = 100_000_000, message = HARGA_RENTANG)
    Integer priceIdr,

    @NotNull(message = SIKLUS_WAJIB)
    BillingPeriod billingPeriod,

    // BR-03
    @NotNull(message = TANGGAL_TAGIHAN_WAJIB)
    @Min(value = 1, message = TANGGAL_TAGIHAN_RENTANG)
    @Max(value = 31, message = TANGGAL_TAGIHAN_RENTANG)
    Integer billingDay,

    @Min(value = 1, message = BULAN_TAGIHAN_RENTANG)
    @Max(value = 12, message = BULAN_TAGIHAN_RENTANG)
    Integer billingMonth,

    // Rentang BR-13 sengaja tidak dicek: bergantung pada "hari ini" di HP.
    @NotNull(message = TAGIHAN_BERIKUTNYA_WAJIB)
    LocalDate nextPaymentDate,

    @NotNull(message = STATUS_WAJIB)
    SubscriptionStatus status,

    @NotNull(message = TANGGAL_STATUS_WAJIB)
    LocalDate statusChangedAt,

    Long categoryId,

    Long catalogServiceId,

    Integer reminderDaysBefore,

    LocalDate trialStartDate,

    LocalDate trialEndDate,

    // BR-08
    @Min(value = 1, message = HARGA_SETELAH_TRIAL_RENTANG)
    @Max(value = 100_000_000, message = HARGA_SETELAH_TRIAL_RENTANG)
    Integer priceAfterTrialIdr,

    Boolean isConverted,

    // Wajib: tanpa version, PUT menjadi "yang terakhir menulis menang" dan perubahan
    // dari perangkat lain hilang diam-diam.
    @NotNull(message = VERSI_WAJIB)
    @Min(value = 0, message = VERSI_RENTANG)
    Long version
) implements DataLangganan {

    /** Nama di-trim sebelum validasi, sama seperti {@link SubscriptionCreateRequest}. */
    public SubscriptionUpdateRequest {
        if (name != null) {
            name = name.trim();
        }
    }
}
