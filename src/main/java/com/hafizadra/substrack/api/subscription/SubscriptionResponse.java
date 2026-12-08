package com.hafizadra.substrack.api.subscription;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Satu langganan untuk aplikasi. Nama kunci sama dengan tabel Drift
 * {@code subscriptions} (termasuk {@code isConverted}), supaya pemetaan di B.3 satu
 * lawan satu; {@code id} di sini menjadi {@code remoteId} di aplikasi. Kolom bernilai
 * null tetap dikirim. {@code userId} sengaja tidak ada: pemiliknya pasti pemegang token.
 */
public record SubscriptionResponse(
    Long id,
    String clientRef,
    String name,
    int priceIdr,
    BillingPeriod billingPeriod,
    int billingDay,
    Integer billingMonth,
    LocalDate nextPaymentDate,
    SubscriptionStatus status,
    LocalDate statusChangedAt,
    Long categoryId,
    Long catalogServiceId,
    Integer reminderDaysBefore,
    LocalDate trialStartDate,
    LocalDate trialEndDate,
    Integer priceAfterTrialIdr,
    boolean isConverted,
    long version,
    Instant createdAt,
    Instant updatedAt) {

    public static SubscriptionResponse from(Subscription s) {
        return new SubscriptionResponse(s.getId(), s.getClientRef(), s.getName(), s.getPriceIdr(),
            s.getBillingPeriod(), s.getBillingDay(), s.getBillingMonth(), s.getNextPaymentDate(),
            s.getStatus(), s.getStatusChangedAt(), s.getCategoryId(), s.getCatalogServiceId(),
            s.getReminderDaysBefore(), s.getTrialStartDate(), s.getTrialEndDate(),
            s.getPriceAfterTrialIdr(), s.isConverted(), s.getVersion(), s.getCreatedAt(), s.getUpdatedAt());
    }
}
