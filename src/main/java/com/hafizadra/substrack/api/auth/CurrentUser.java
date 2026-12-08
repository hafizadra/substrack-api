package com.hafizadra.substrack.api.auth;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.hafizadra.substrack.api.common.UnauthorizedException;
import com.hafizadra.substrack.api.user.UserRepository;

/**
 * Id pengguna pemilik token, untuk semua endpoint yang datanya milik pengguna
 * (langganan, B.1.6–B.1.8).
 *
 * <p>Spring Security hanya memastikan token sah secara kriptografi; ia tidak tahu
 * apakah penggunanya masih ada. Token akun yang sudah dihapus tetap "sah" sampai
 * kedaluwarsa. Tanpa pemeriksaan ini, GET menjawab daftar kosong atau 404, dan
 * POST gagal di foreign key user_id menjadi 500. Keputusan B.1.4 meminta kasus ini
 * dijawab 401 yang sama dengan token tidak valid.
 */
@Component
public class CurrentUser {

    private final UserRepository users;

    public CurrentUser(UserRepository users) {
        this.users = users;
    }

    /** Id dari klaim {@code sub}; 401 bila bukan angka atau penggunanya sudah tidak ada. */
    @Transactional(readOnly = true)
    public long id(Jwt jwt) {
        long userId;
        try {
            userId = Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException e) {
            // Hanya mungkin bila kunci server bocor dan dipakai membuat token palsu;
            // tetap dijawab seperti token tidak valid, bukan 500.
            throw new UnauthorizedException();
        }
        if (!users.existsById(userId)) {
            throw new UnauthorizedException();
        }
        return userId;
    }
}
