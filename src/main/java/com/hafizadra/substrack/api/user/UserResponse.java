package com.hafizadra.substrack.api.user;

import java.time.Instant;

/**
 * Profil pengguna yang aman dikirim ke aplikasi: tanpa password maupun hash.
 * Dipakai oleh register (B.1.3), login (bagian {@code user}), dan GET /auth/me (B.1.4).
 *
 * <p>{@code displayName} (US-17, P.1.1) bernilai null bila belum diisi; kuncinya tetap
 * dikirim. Aplikasi versi lama mengabaikan kunci yang tidak dikenalnya, jadi field ini
 * aman ditambahkan. {@code passwordChangedAt} sengaja tidak dikirim.
 */
public record UserResponse(Long id, String email, String displayName, String role, Instant createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole().name(),
            user.getCreatedAt());
    }
}
