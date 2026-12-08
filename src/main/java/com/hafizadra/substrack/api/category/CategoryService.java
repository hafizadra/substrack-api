package com.hafizadra.substrack.api.category;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {

    private final CategoryRepository categories;

    public CategoryService(CategoryRepository categories) {
        this.categories = categories;
    }

    /**
     * Semua kategori, urut id naik. Urutan seed sudah bermakna ("Lainnya" terakhir)
     * dan sama dengan urutan di aplikasi, jadi daftar di HP tidak berubah setelah
     * sinkronisasi.
     */
    @Transactional(readOnly = true)
    public List<CategoryResponse> semua() {
        return categories.findAllByOrderByIdAsc().stream()
            .map(CategoryResponse::from)
            .toList();
    }
}
