package com.hafizadra.substrack.api.auth;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body PATCH /api/v1/auth/me (US-17 PR-2): nama tampilan.
 *
 * <p>Nilai null, kunci yang tidak dikirim ({@code {}}), dan teks kosong setelah trim
 * semuanya berarti "hapus nama". Record tidak bisa membedakan kunci yang tidak dikirim
 * dari null, dan aplikasi selalu mengirim kuncinya.
 *
 * <p>@Size menghitung unit UTF-16, sama dengan String.length di Dart. CHECK di tabel
 * menghitung code point (CHAR_LENGTH), yang tidak pernah lebih banyak, jadi nama yang
 * lolos di sini selalu lolos CHECK.
 */
public record UpdateDisplayNameRequest(
    @Size(max = 50, message = "Nama maksimal 50 karakter")
    // \p{Cc}: baris baru, tab, dan karakter kontrol lain. \p{Zl} dan \p{Zp}: pemisah
    // baris dan paragraf Unicode (U+2028, U+2029), yang juga tampil sebagai baris baru.
    // Server sedikit lebih ketat dari HP untuk dua karakter itu (architecture 7.5.1).
    @Pattern(regexp = "[^\\p{Cc}\\p{Zl}\\p{Zp}]*", message = "Nama tidak boleh berisi baris baru")
    String displayName
) {

    /**
     * Normalisasi sebelum validasi (pola RegisterRequest). trim() juga membuang baris baru
     * di tepi, sama dengan trim() Dart di HP; yang ditolak hanya baris baru di tengah.
     */
    public UpdateDisplayNameRequest {
        if (displayName != null) {
            displayName = displayName.trim();
            if (displayName.isEmpty()) {
                displayName = null;
            }
        }
    }
}
