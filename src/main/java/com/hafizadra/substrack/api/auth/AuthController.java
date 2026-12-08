package com.hafizadra.substrack.api.auth;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.hafizadra.substrack.api.config.OpenApiConfig;
import com.hafizadra.substrack.api.user.UserResponse;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * US-01: daftar akun. Tidak mengembalikan token; aplikasi langsung memanggil
     * login setelah ini supaya token hanya dibuat di satu tempat.
     */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    /** US-01 AC3: masuk dan menerima access token JWT (berlaku 7 hari). */
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    /**
     * Profil pemilik token. Saat method ini dipanggil, token sudah diperiksa oleh
     * Spring Security; {@code jwt} berisi klaim yang sudah terbukti sah.
     */
    @GetMapping("/me")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return authService.profil(Long.parseLong(jwt.getSubject()));
    }
}
