package com.hafizadra.substrack.api.subscription;

import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Satu langganan milik satu pengguna, dipetakan ke tabel {@code subscriptions} dari
 * V1__init.sql. Aturan bisnisnya (BR-03, BR-04, BR-06, BR-08, BR-09) dijaga CHECK di
 * tabel dan, mulai B.1.7, di service. Entity ini tidak pernah dikirim sebagai JSON;
 * response memakai {@link SubscriptionResponse}.
 *
 * <p>B.1.6 hanya membaca, jadi belum ada cara membuat atau mengubah objek ini dari
 * kode aplikasi; factory dan pengisian waktu ditambahkan di B.1.7.
 */
@Entity
@Table(name = "subscriptions")
public class Subscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Angka FK biasa, bukan @ManyToOne User: yang dibutuhkan hanya id untuk
    // membatasi pemilik, dan relasi lazy rawan error karena open-in-view=false.
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "client_ref", nullable = false, length = 64, updatable = false)
    private String clientRef;

    @Column(nullable = false, length = 100)
    private String name;

    /** Rupiah utuh (BR-08). */
    @Column(name = "price_idr", nullable = false)
    private int priceIdr;

    // Hibernate memetakan enum STRING di MySQL sebagai kolom ENUM(...), sedangkan
    // skema memakai VARCHAR + CHECK. Tanpa @JdbcTypeCode ddl-auto=validate gagal.
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "billing_period", nullable = false, length = 10)
    private BillingPeriod billingPeriod;

    /** BR-03: 1–31. */
    @Column(name = "billing_day", nullable = false)
    private int billingDay;

    /** BR-03: hanya terisi untuk YEARLY. */
    @Column(name = "billing_month")
    private Integer billingMonth;

    @Column(name = "next_payment_date", nullable = false)
    private LocalDate nextPaymentDate;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private SubscriptionStatus status;

    /** BR-09: tanggal status terakhir berubah. */
    @Column(name = "status_changed_at", nullable = false)
    private LocalDate statusChangedAt;

    /** null = Tanpa Kategori. */
    @Column(name = "category_id")
    private Long categoryId;

    @Column(name = "catalog_service_id")
    private Long catalogServiceId;

    /** null = pengingat mati (BR-04). */
    @Column(name = "reminder_days_before")
    private Integer reminderDaysBefore;

    /** BR-06: ketiga kolom trial wajib terisi bila status TRIAL. */
    @Column(name = "trial_start_date")
    private LocalDate trialStartDate;

    @Column(name = "trial_end_date")
    private LocalDate trialEndDate;

    @Column(name = "price_after_trial_idr")
    private Integer priceAfterTrialIdr;

    @Column(name = "is_converted", nullable = false)
    private boolean converted;

    /**
     * Optimistic lock untuk PUT (B.1.8): Hibernate menambah angka ini setiap UPDATE
     * dan menolak UPDATE bila angka di database sudah berubah.
     */
    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Wajib ada untuk JPA. */
    protected Subscription() {
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getClientRef() {
        return clientRef;
    }

    public String getName() {
        return name;
    }

    public int getPriceIdr() {
        return priceIdr;
    }

    public BillingPeriod getBillingPeriod() {
        return billingPeriod;
    }

    public int getBillingDay() {
        return billingDay;
    }

    public Integer getBillingMonth() {
        return billingMonth;
    }

    public LocalDate getNextPaymentDate() {
        return nextPaymentDate;
    }

    public SubscriptionStatus getStatus() {
        return status;
    }

    public LocalDate getStatusChangedAt() {
        return statusChangedAt;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public Long getCatalogServiceId() {
        return catalogServiceId;
    }

    public Integer getReminderDaysBefore() {
        return reminderDaysBefore;
    }

    public LocalDate getTrialStartDate() {
        return trialStartDate;
    }

    public LocalDate getTrialEndDate() {
        return trialEndDate;
    }

    public Integer getPriceAfterTrialIdr() {
        return priceAfterTrialIdr;
    }

    public boolean isConverted() {
        return converted;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
