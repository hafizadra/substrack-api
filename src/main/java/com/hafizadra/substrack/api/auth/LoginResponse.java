package com.hafizadra.substrack.api.auth;

import com.hafizadra.substrack.api.user.UserResponse;

/**
 * Hasil login (US-01). Aplikasi mengirim {@code accessToken} di header
 * {@code Authorization: Bearer <accessToken>}.
 *
 * @param tokenType selalu "Bearer"
 * @param expiresIn masa berlaku token dalam detik (7 hari = 604800)
 */
public record LoginResponse(String accessToken, String tokenType, long expiresIn, UserResponse user) {

    public static LoginResponse bearer(String accessToken, long expiresIn, UserResponse user) {
        return new LoginResponse(accessToken, "Bearer", expiresIn, user);
    }
}
