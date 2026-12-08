package com.hafizadra.substrack.api.catalog;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CatalogServiceRepository extends JpaRepository<CatalogService, Long> {

    /** Layanan dengan status aktif tertentu, urut id naik. */
    List<CatalogService> findAllByActiveOrderByIdAsc(boolean active);
}
