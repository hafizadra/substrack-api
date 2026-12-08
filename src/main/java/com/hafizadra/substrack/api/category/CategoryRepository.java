package com.hafizadra.substrack.api.category;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    /** Urut id naik, sama dengan LocalCategoryRepository di aplikasi. */
    List<Category> findAllByOrderByIdAsc();
}
