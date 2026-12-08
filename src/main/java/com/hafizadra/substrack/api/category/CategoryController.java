package com.hafizadra.substrack.api.category;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Daftar kategori. Publik tanpa token (lihat SecurityConfig), dan sengaja tanpa
 * @SecurityRequirement supaya di Swagger UI tidak bergembok.
 */
@RestController
@Tag(name = "Kategori", description = "Data referensi, publik tanpa token")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @Operation(summary = "Semua kategori",
        description = "6 kategori seed, urut id naik; ID sama dengan seed di aplikasi. Jawaban: 200.")
    @GetMapping("/api/v1/categories")
    public List<CategoryResponse> semua() {
        return categoryService.semua();
    }
}
