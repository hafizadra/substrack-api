package com.hafizadra.substrack.api.user;

import java.time.Instant;

/**
 * Profil pengguna yang aman dikirim ke aplikasi: tanpa password maupun hash.
 * Dipakai oleh register (B.1.3) dan GET /auth/me (B.1.4).
 */
public record UserResponse(Long id, String email, String role, Instant createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getRole().name(), user.getCreatedAt());
    }
}
