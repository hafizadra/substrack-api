package com.hafizadra.substrack.api.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Pengaturan JWT dari application.yml (awalan {@code substrack.jwt}).
 *
 * @param secret rahasia HS256 dari SUBSTRACK_JWT_SECRET; diperiksa panjangnya di {@link JwtConfig}
 * @param issuer nilai klaim {@code iss}, juga dicek saat token dibaca
 * @param ttl masa berlaku token (7 hari, tanpa refresh token)
 */
@ConfigurationProperties(prefix = "substrack.jwt")
public record JwtProperties(String secret, String issuer, Duration ttl) {

    /** Rahasia tidak boleh ikut tercetak bila objek ini masuk log. */
    @Override
    public String toString() {
        return "JwtProperties[secret=***, issuer=" + issuer + ", ttl=" + ttl + "]";
    }
}
