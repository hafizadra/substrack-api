package com.hafizadra.substrack.api.config;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

/**
 * Kunci, pembuat, dan pemeriksa JWT HS256 (B.1.4).
 *
 * <p>HS256 memakai satu kunci rahasia untuk menandatangani sekaligus memeriksa token.
 * Siapa pun yang tahu kuncinya bisa membuat token palsu, jadi kunci hanya ada di .env.
 */
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfig {

    /** HS256 butuh kunci minimal 256 bit (RFC 7518 bagian 3.2). */
    static final int MIN_KEY_BYTES = 32;

    /**
     * Mengubah rahasia menjadi kunci HMAC. Rahasia dipakai apa adanya sebagai byte
     * UTF-8 (tidak di-decode Base64). Aplikasi sengaja gagal start bila rahasia
     * kosong atau terlalu pendek, karena kunci lemah membuat token mudah dipalsukan.
     * Pesan error tidak pernah memuat nilai rahasia.
     */
    static SecretKey kunciHs256(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("SUBSTRACK_JWT_SECRET belum diisi. Lihat .env.example.");
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_KEY_BYTES) {
            throw new IllegalStateException(
                "SUBSTRACK_JWT_SECRET terlalu pendek: minimal 32 byte (256 bit). Buat ulang dengan: openssl rand -base64 32");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    SecretKey jwtSecretKey(JwtProperties properties) {
        return kunciHs256(properties.secret());
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
        return NimbusJwtEncoder.withSecretKey(jwtSecretKey).build();
    }

    /**
     * Algoritma dikunci ke HS256, jadi token "alg: none" atau algoritma lain ditolak.
     * Validator bawaan memeriksa exp/nbf (toleransi jam 60 detik) dan iss.
     */
    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtSecretKey, JwtProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSecretKey)
            .macAlgorithm(MacAlgorithm.HS256)
            .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.issuer()));
        return decoder;
    }

    /**
     * Klaim {@code role} ("USER") menjadi hak akses ROLE_USER, supaya nanti aturan
     * seperti hasRole("ADMIN") bisa dipakai tanpa membaca database.
     */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter peran = new JwtGrantedAuthoritiesConverter();
        peran.setAuthoritiesClaimName("role");
        peran.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(peran);
        return converter;
    }
}
