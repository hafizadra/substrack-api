package com.hafizadra.substrack.api.category;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Daftar kategori. Publik tanpa token (lihat SecurityConfig), dan sengaja tanpa
 * @SecurityRequirement supaya di Swagger UI tidak bergembok.
 */
@RestController
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping("/api/v1/categories")
    public List<CategoryResponse> semua() {
        return categoryService.semua();
    }
}
