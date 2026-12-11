package com.hafizadra.substrack.api.auth;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.hafizadra.substrack.api.config.JwtProperties;
import com.hafizadra.substrack.api.user.User;

/**
 * Membuat access token JWT. Isi token hanya id dan peran: isi JWT bisa dibaca siapa
 * pun (hanya ditandatangani, tidak dienkripsi), jadi email tidak ikut dimasukkan.
 */
@Service
public class TokenService {

    private final JwtEncoder encoder;
    private final JwtProperties properties;

    public TokenService(JwtEncoder encoder, JwtProperties properties) {
        this.encoder = encoder;
        this.properties = properties;
    }

    public String buat(User user) {
        // JWT menyimpan waktu dalam detik; dipotong agar exp - iat tepat sama dengan ttl.
        return buat(user, Instant.now().truncatedTo(ChronoUnit.SECONDS));
    }

    /**
     * Token dengan iat tertentu. Dipakai ganti password (US-17, P.1.2): iat harus sama
     * persis dengan password_changed_at yang baru disimpan, supaya token ini lolos
     * CurrentUser sedangkan token yang terbit lebih awal ditolak. {@code sekarang} harus
     * sudah dipotong ke detik.
     */
    public String buat(User user, Instant sekarang) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .subject(user.getId().toString())
            .claim("role", user.getRole().name())
            .issuer(properties.issuer())
            .issuedAt(sekarang)
            .expiresAt(sekarang.plus(properties.ttl()))
            .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public long masaBerlakuDetik() {
        return properties.ttl().toSeconds();
    }
}
