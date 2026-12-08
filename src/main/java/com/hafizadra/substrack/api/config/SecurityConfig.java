package com.hafizadra.substrack.api.config;

import java.util.Arrays;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Aturan akses HTTP.
 *
 * <p>Terbuka tanpa login: health check, Swagger, register, dan login. Semua alamat
 * lain wajib membawa header {@code Authorization: Bearer <JWT>} (B.1.4); tanpa token
 * yang sah jawabannya 401 berformat ProblemDetail. Server stateless (tanpa session,
 * cookie, atau CSRF) karena kliennya aplikasi mobile.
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
        "/api/v1/auth/login",
    };

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
            ProblemAuthenticationEntryPoint entryPoint,
            JwtAuthenticationConverter jwtAuthenticationConverter) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .httpBasic(basic -> basic.disable())
            .formLogin(form -> form.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(PUBLIC_PATHS).permitAll()
                .requestMatchers(HttpMethod.POST, PUBLIC_POST_PATHS).permitAll()
                .anyRequest().authenticated())
            // Resource server: filter yang membaca Bearer token dan memeriksanya
            // dengan JwtDecoder dari JwtConfig. Entry point dipasang di dua tempat:
            // untuk token yang ditolak (di sini) dan untuk permintaan tanpa token
            // sama sekali (exceptionHandling).
            .oauth2ResourceServer(oauth -> oauth
                .bearerTokenResolver(bearerTokenResolver())
                .authenticationEntryPoint(entryPoint)
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)))
            .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(entryPoint));
        return http.build();
    }

    /**
     * Header Authorization diabaikan di register dan login. Tanpa ini, aplikasi yang
     * masih mengirim token lama (misalnya sudah kedaluwarsa) justru gagal login
     * dengan 401, padahal login adalah cara mendapatkan token baru.
     */
    private static BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver bawaan = new DefaultBearerTokenResolver();
        RequestMatcher tanpaToken = new OrRequestMatcher(Arrays.stream(PUBLIC_POST_PATHS)
            .map(path -> (RequestMatcher) PathPatternRequestMatcher.pathPattern(HttpMethod.POST, path))
            .toList());
        return request -> tanpaToken.matches(request) ? null : bawaan.resolve(request);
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
