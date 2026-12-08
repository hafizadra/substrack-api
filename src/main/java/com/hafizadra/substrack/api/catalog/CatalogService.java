package com.hafizadra.substrack.api.catalog;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Satu layanan di katalog (US-03), misalnya Netflix atau Spotify, dipetakan ke tabel
 * {@code catalog_services} dari V1__init.sql. Nama kelas mengikuti tabel; ini entity,
 * bukan @Service Spring (logikanya ada di {@link CatalogQueryService}).
 *
 * <p>Isinya hanya dari seed V2 dan server tidak mengubahnya di Tahap 2 (US-14 belum
 * dikerjakan), jadi {@link Immutable}. Response memakai {@link CatalogServiceResponse}.
 */
@Entity
@Immutable
@Table(name = "catalog_services")
public class CatalogService {

    @Id
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    // Angka FK biasa, bukan @ManyToOne Category: JSON hanya butuh id-nya, dan relasi
    // lazy rawan error di luar transaksi karena open-in-view=false.
    @Column(name = "category_id", nullable = false)
    private Long categoryId;

    @Column(name = "logo_asset", length = 255)
    private String logoAsset;

    /** Tautan halaman pembatalan (US-13); belum diisi di seed. */
    @Column(name = "cancellation_url", length = 500)
    private String cancellationUrl;

    /** US-14 menonaktifkan layanan, bukan menghapusnya. */
    @Column(name = "is_active", nullable = false)
    private boolean active;

    /** Wajib ada untuk JPA. */
    protected CatalogService() {
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public String getLogoAsset() {
        return logoAsset;
    }

    public String getCancellationUrl() {
        return cancellationUrl;
    }

    public boolean isActive() {
        return active;
    }
}
