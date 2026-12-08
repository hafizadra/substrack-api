package com.hafizadra.substrack.api.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Aturan akses HTTP.
 *
 * <p>Terbuka tanpa login: health check, Swagger, dan register (B.1.3). Semua alamat
 * lain ditolak. Server stateless (tanpa session, cookie, atau CSRF) karena kliennya
 * aplikasi mobile. Login JWT ditambahkan di B.1.4.
 */
@Configuration
public class SecurityConfig {

    static final String[] PUBLIC_PATHS = {
        "/actuator/health",
        "/v3/api-docs/**",
        "/swagger-ui/**",
        "/swagger-ui.html",
    };

    static final String[] PUBLIC_POST_PATHS = {
        "/api/v1/auth/register",
    };

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .httpBasic(basic -> basic.disable())
            .formLogin(form -> form.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(PUBLIC_PATHS).permitAll()
                .requestMatchers(HttpMethod.POST, PUBLIC_POST_PATHS).permitAll()
                .anyRequest().authenticated());
        return http.build();
    }

    /**
     * BCrypt langsung, bukan DelegatingPasswordEncoder, supaya kolom password_hash
     * berisi hash "$2a$..." murni tanpa awalan "{bcrypt}". Strength bawaan 10.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
