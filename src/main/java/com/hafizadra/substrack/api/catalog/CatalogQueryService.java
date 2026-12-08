package com.hafizadra.substrack.api.catalog;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Membaca katalog layanan. Dinamai CatalogQueryService karena nama
 * "CatalogServiceService" membingungkan; {@link CatalogService} adalah entity.
 */
@Service
public class CatalogQueryService {

    private final CatalogServiceRepository catalogServices;

    public CatalogQueryService(CatalogServiceRepository catalogServices) {
        this.catalogServices = catalogServices;
    }

    /**
     * Layanan yang aktif ({@code true}) atau yang nonaktif ({@code false}), urut id
     * naik. Urutan seed sudah dikelompokkan per kategori, dan urutan menurut nama
     * akan mengacak kelompok itu.
     */
    @Transactional(readOnly = true)
    public List<CatalogServiceResponse> menurutStatus(boolean active) {
        return catalogServices.findAllByActiveOrderByIdAsc(active).stream()
            .map(CatalogServiceResponse::from)
            .toList();
    }
}
