package com.hafizadra.substrack.api.catalog;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Parameter;

/**
 * Katalog layanan untuk pemilih layanan di aplikasi (US-03). Publik tanpa token
 * (lihat SecurityConfig), dan sengaja tanpa @SecurityRequirement supaya di Swagger
 * UI tidak bergembok.
 */
@RestController
public class CatalogServiceController {

    private final CatalogQueryService catalogQueryService;

    public CatalogServiceController(CatalogQueryService catalogQueryService) {
        this.catalogQueryService = catalogQueryService;
    }

    /**
     * Bawaan hanya layanan aktif, karena pemilih layanan tidak boleh menawarkan
     * layanan yang sudah dinonaktifkan (US-14). Nilai selain true/false dijawab 400
     * oleh GlobalExceptionHandler.
     */
    @GetMapping("/api/v1/catalog-services")
    public List<CatalogServiceResponse> daftar(
            @Parameter(description = "true = hanya layanan aktif (bawaan), false = hanya yang nonaktif")
            @RequestParam(defaultValue = "true") boolean active) {
        return catalogQueryService.menurutStatus(active);
    }
}
