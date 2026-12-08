package com.hafizadra.substrack.api.subscription;

import java.time.LocalDate;

/**
 * Isi satu langganan yang dikirim klien, sama untuk POST (B.1.7) dan PUT (B.1.8).
 * Kedua record request mengimplementasikannya otomatis karena accessor record-nya
 * bernama sama. Dengan begitu {@link SubscriptionRules#periksa}, validasi Service, dan
 * {@link Subscription} hanya ditulis sekali, sehingga aturan PUT pasti sama dengan POST.
 *
 * <p>Kolom milik server ({@code id}, {@code clientRef} setelah dibuat, {@code version},
 * waktu) sengaja tidak ada di sini.
 */
interface DataLangganan {

    String name();

    Integer priceIdr();

    BillingPeriod billingPeriod();

    Integer billingDay();

    Integer billingMonth();

    LocalDate nextPaymentDate();

    SubscriptionStatus status();

    LocalDate statusChangedAt();

    Long categoryId();

    Long catalogServiceId();

    Integer reminderDaysBefore();

    LocalDate trialStartDate();

    LocalDate trialEndDate();

    Integer priceAfterTrialIdr();

    Boolean isConverted();
}
