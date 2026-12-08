package com.hafizadra.substrack.api.subscription;

import static com.hafizadra.substrack.api.subscription.SubscriptionRules.BULAN_TAGIHAN_RENTANG;
import static com.hafizadra.substrack.api.subscription.SubscriptionRules.CLIENT_REF_FORMAT;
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

import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body POST /api/v1/subscriptions (B.1.7). Kunci sama dengan {@link SubscriptionResponse}
 * tanpa {@code id}, {@code version}, {@code createdAt}, {@code updatedAt}: nilai itu milik
 * server. Pemilik selalu diambil dari token; {@code userId} di body diabaikan karena
 * memang tidak ada di record ini.
 *
 * <p>Angka memakai tipe pembungkus ({@code Integer}) supaya kolom yang tidak dikirim
 * terbaca null dan dilaporkan "wajib diisi", bukan diam-diam menjadi 0. Aturan antarkolom
 * ada di {@link SubscriptionRules}.
 *
 * @param clientRef penanda dari aplikasi agar POST aman diulang; boleh tidak dikirim,
 *     server lalu membuat UUID
 * @param statusChangedAt wajib dari klien: "hari ini" milik HP (BR-09, BR-13)
 * @param reminderDaysBefore null = pengingat mati (BR-04); server tidak mengisi bawaan
 * @param isConverted null dibaca false
 */
public record SubscriptionCreateRequest(
    @Pattern(regexp = "^[A-Za-z0-9_-]{1,64}$", message = CLIENT_REF_FORMAT)
    String clientRef,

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

    Boolean isConverted
) implements DataLangganan {

    /**
     * Nama di-trim sebelum validasi, sama seperti CHECK chk_subscriptions_name yang
     * mengukur TRIM(name): "   " menjadi "" lalu ditolak @NotBlank, dan "  Netflix  "
     * disimpan "Netflix".
     */
    public SubscriptionCreateRequest {
        if (name != null) {
            name = name.trim();
        }
    }
}
