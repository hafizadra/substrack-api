package com.hafizadra.substrack.api.catalog;

/**
 * Satu layanan katalog untuk aplikasi. Nama kolom sama dengan tabel Drift
 * {@code catalog_services} (termasuk {@code isActive}), supaya pemetaan di B.3
 * satu lawan satu. Kolom bernilai null tetap dikirim sebagai {@code null}.
 */
public record CatalogServiceResponse(
    Long id,
    String name,
    Long categoryId,
    String logoAsset,
    String cancellationUrl,
    boolean isActive) {

    public static CatalogServiceResponse from(CatalogService service) {
        return new CatalogServiceResponse(service.getId(), service.getName(), service.getCategoryId(),
            service.getLogoAsset(), service.getCancellationUrl(), service.isActive());
    }
}
