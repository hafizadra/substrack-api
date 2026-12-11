package com.hafizadra.substrack.api.auth;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.hafizadra.substrack.api.common.UnauthorizedException;
import com.hafizadra.substrack.api.user.StatusPassword;
import com.hafizadra.substrack.api.user.UserRepository;

/**
 * Id pengguna pemilik token, untuk semua endpoint bertoken: langganan (B.1.6–B.1.8)
 * dan GET /auth/me (sejak P.1.1).
 *
 * <p>Spring Security hanya memastikan token sah secara kriptografi; ia tidak tahu
 * apakah penggunanya masih ada. Token akun yang sudah dihapus tetap "sah" sampai
 * kedaluwarsa. Tanpa pemeriksaan ini, GET menjawab daftar kosong atau 404, dan
 * POST gagal di foreign key user_id menjadi 500. Keputusan B.1.4 meminta kasus ini
 * dijawab 401 yang sama dengan token tidak valid.
 *
 * <p>P.1.1 (US-17 AC3): JWT tidak bisa dihapus, jadi token lama "dicabut" dengan
 * membandingkan iat-nya dengan password_changed_at di database. Pemeriksaan ada di
 * sini, bukan di JwtDecoder, supaya pemeriksaan kriptografi tetap tanpa database dan
 * satu aturan berlaku untuk semua endpoint bertoken.
 */
@Component
public class CurrentUser {

    private final UserRepository users;

    public CurrentUser(UserRepository users) {
        this.users = users;
    }

    /**
     * Id dari klaim {@code sub}; 401 bila bukan angka, penggunanya sudah tidak ada, atau
     * token terbit sebelum password terakhir diganti.
     */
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
        StatusPassword status = users.findStatusPasswordById(userId).orElseThrow(UnauthorizedException::new);
        if (tokenDicabut(jwt.getIssuedAt(), status.passwordChangedAt())) {
            throw new UnauthorizedException();
        }
        return userId;
    }

    /**
     * Aturan pencabutan (architecture 7.5.4). {@code iat} JWT hanya berketelitian detik,
     * jadi password_changed_at juga dipotong ke detik sebelum dibandingkan (K1): token
     * baru dari ganti password, yang terbit di detik yang sama, tetap lolos walaupun
     * kolomnya terisi milidetik. Batasan yang diketahui: token lain yang terbit di detik
     * yang sama tepat sebelum penggantian juga lolos (celah paling lama 1 detik).
     */
    static boolean tokenDicabut(Instant iat, Instant passwordChangedAt) {
        if (passwordChangedAt == null) {
            // Belum pernah ganti password, termasuk semua akun yang ada sebelum V3 (R1).
            return false;
        }
        if (iat == null) {
            // K2: token buatan server selalu punya iat; tanpa iat tidak bisa dibuktikan
            // terbit sesudah penggantian.
            return true;
        }
        return iat.isBefore(passwordChangedAt.truncatedTo(ChronoUnit.SECONDS));
    }
}
