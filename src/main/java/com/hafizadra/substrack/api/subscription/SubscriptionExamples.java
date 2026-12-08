package com.hafizadra.substrack.api.subscription;

/**
 * Contoh body untuk Swagger UI, supaya demo tidak perlu mengetik JSON dari nol.
 * Disimpan di sini, bukan sebagai @Schema(example) di record request, karena test
 * B.1.8 memastikan anotasi SubscriptionCreateRequest dan SubscriptionUpdateRequest
 * tetap sama. OpenApiDocsTest mengirim setiap contoh ini ke server dan memastikan
 * semuanya diterima, jadi contoh tidak bisa basi diam-diam.
 *
 * <p>Konstanta harus berupa teks literal karena nilai anotasi wajib konstanta.
 */
final class SubscriptionExamples {

    /** ACTIVE bulanan. Tanpa clientRef: setiap kali dicoba membuat langganan baru. */
    static final String BULANAN = """
        {
          "name": "Netflix",
          "priceIdr": 54990,
          "billingPeriod": "MONTHLY",
          "billingDay": 12,
          "nextPaymentDate": "2026-12-12",
          "status": "ACTIVE",
          "statusChangedAt": "2026-12-08",
          "categoryId": 1,
          "catalogServiceId": 1,
          "reminderDaysBefore": 3
        }""";

    /** BR-06: TRIAL wajib ketiga kolom trial, dan priceIdr = priceAfterTrialIdr. */
    static final String TRIAL = """
        {
          "name": "Spotify",
          "priceIdr": 59990,
          "billingPeriod": "MONTHLY",
          "billingDay": 31,
          "nextPaymentDate": "2026-12-31",
          "status": "TRIAL",
          "statusChangedAt": "2026-12-01",
          "categoryId": 2,
          "catalogServiceId": 9,
          "reminderDaysBefore": 3,
          "trialStartDate": "2026-12-01",
          "trialEndDate": "2026-12-31",
          "priceAfterTrialIdr": 59990
        }""";

    /** BR-03: YEARLY wajib billingMonth. Pengingat 7 hari boleh karena bukan WEEKLY (BR-04). */
    static final String TAHUNAN = """
        {
          "name": "Google One",
          "priceIdr": 269000,
          "billingPeriod": "YEARLY",
          "billingDay": 15,
          "billingMonth": 3,
          "nextPaymentDate": "2027-03-15",
          "status": "ACTIVE",
          "statusChangedAt": "2026-12-08",
          "categoryId": 4,
          "catalogServiceId": 19,
          "reminderDaysBefore": 7
        }""";

    /** Body lengkap PUT: harga Netflix naik. version harus sama dengan hasil GET terakhir. */
    static final String UBAH = """
        {
          "name": "Netflix",
          "priceIdr": 65990,
          "billingPeriod": "MONTHLY",
          "billingDay": 12,
          "nextPaymentDate": "2026-12-12",
          "status": "ACTIVE",
          "statusChangedAt": "2026-12-08",
          "categoryId": 1,
          "catalogServiceId": 1,
          "reminderDaysBefore": 3,
          "version": 0
        }""";

    private SubscriptionExamples() {
    }
}
