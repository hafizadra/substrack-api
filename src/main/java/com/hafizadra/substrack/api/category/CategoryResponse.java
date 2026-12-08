package com.hafizadra.substrack.api.category;

/** Satu kategori untuk aplikasi; kolomnya sama dengan model Category di Drift. */
public record CategoryResponse(Long id, String name, String icon, String color) {

    public static CategoryResponse from(Category category) {
        return new CategoryResponse(category.getId(), category.getName(), category.getIcon(), category.getColor());
    }
}
