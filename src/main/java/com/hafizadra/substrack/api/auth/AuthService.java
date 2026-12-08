package com.hafizadra.substrack.api.auth;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hafizadra.substrack.api.common.UnauthorizedException;
import com.hafizadra.substrack.api.user.User;
import com.hafizadra.substrack.api.user.UserRepository;
import com.hafizadra.substrack.api.user.UserResponse;

@Service
public class AuthService {

    /** BCrypt hanya membaca 72 byte pertama; yang lebih panjang tidak pernah bisa didaftarkan. */
    private static final int BCRYPT_MAX_BYTES = 72;

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    /**
     * Hash BCrypt untuk dibandingkan saat email tidak ditemukan. Dibuat sekali saat
     * start dengan encoder yang sama, jadi biaya (strength) dan waktunya setara dengan
     * hash asli. Password aslinya acak dan langsung dibuang.
     */
    private final String dummyHash;

    /** Pengganti password yang melewati 72 byte, supaya BCrypt tetap dijalankan. */
    private final String passwordPengganti;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, TokenService tokenService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
        this.passwordPengganti = UUID.randomUUID().toString();
    }

    /** US-01: membuat akun baru. Email di request sudah dinormalisasi. */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        if (users.existsByEmail(request.email())) {
            throw new EmailTakenException();
        }
        User user = User.baru(request.email(), passwordEncoder.encode(request.password()));
        try {
            // flush sekarang agar pelanggaran UNIQUE muncul di sini, bukan saat commit.
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Dua request bersamaan bisa sama-sama lolos existsByEmail; yang kalah
            // ditolak uk_users_email. Pelanggaran constraint lain tetap dilempar.
            if (melanggarEmailUnik(e)) {
                throw new EmailTakenException();
            }
            throw e;
        }
        return UserResponse.from(user);
    }

    /**
     * US-01 AC3: login. Email tidak terdaftar dan password salah menghasilkan
     * exception yang sama. BCrypt selalu dijalankan tepat sekali, termasuk saat email
     * tidak ditemukan (terhadap dummyHash), supaya lama respons juga tidak membedakan
     * keduanya.
     */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        User user = users.findByEmail(request.email()).orElse(null);
        boolean passwordBisaValid = request.password().getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_BYTES;

        String hash = user != null ? user.getPasswordHash() : dummyHash;
        String kandidat = passwordBisaValid ? request.password() : passwordPengganti;
        boolean cocok = passwordEncoder.matches(kandidat, hash);

        if (user == null || !passwordBisaValid || !cocok) {
            throw new InvalidCredentialsException();
        }
        return LoginResponse.bearer(tokenService.buat(user), tokenService.masaBerlakuDetik(), UserResponse.from(user));
    }

    /**
     * GET /auth/me: profil pemilik token. Token yang sah tetapi penggunanya sudah
     * tidak ada diperlakukan seperti token tidak valid (401).
     */
    @Transactional(readOnly = true)
    public UserResponse profil(long userId) {
        return users.findById(userId)
            .map(UserResponse::from)
            .orElseThrow(UnauthorizedException::new);
    }

    private static boolean melanggarEmailUnik(DataIntegrityViolationException e) {
        String message = e.getMostSpecificCause().getMessage();
        return message != null && message.contains("uk_users_email");
    }
}
