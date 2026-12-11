package com.hafizadra.substrack.api.auth;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hafizadra.substrack.api.common.FieldValidationException;
import com.hafizadra.substrack.api.common.UnauthorizedException;
import com.hafizadra.substrack.api.user.User;
import com.hafizadra.substrack.api.user.UserRepository;
import com.hafizadra.substrack.api.user.UserResponse;

/**
 * Profil pemilik token (US-17, tugas P.1.2; architecture 7.5.2–7.5.4).
 *
 * <p>Urutan pemeriksaan untuk email dan password: token (CurrentUser, di controller) →
 * bentuk (@Valid) → password saat ini → aturan bisnis. Password dicek sebelum email
 * unik, supaya endpoint ini tidak bisa dipakai menebak email terdaftar tanpa tahu
 * password: password salah dan email dipakai sekaligus dijawab 400, bukan 409.
 */
@Service
public class ProfileService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    public ProfileService(UserRepository users, PasswordEncoder passwordEncoder, TokenService tokenService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
    }

    /** PATCH /auth/me (PR-2). Nama sudah di-trim; null = dihapus. Tanpa password. */
    @Transactional
    public UserResponse ubahNamaTampilan(long userId, UpdateDisplayNameRequest request) {
        User user = muat(userId);
        user.ubahNamaTampilan(request.displayName());
        return UserResponse.from(users.saveAndFlush(user));
    }

    /** PUT /auth/me/email (PR-3, PR-4, PR-5). Tidak mencabut token (P6). */
    @Transactional
    public UserResponse ubahEmail(long userId, ChangeEmailRequest request) {
        User user = muat(userId);
        periksaPasswordSaatIni(request.currentPassword(), user);

        if (request.email().equals(user.getEmail())) {
            // "Dipakai" oleh diri sendiri bukan bentrok (R3). Tidak ada yang diubah, jadi
            // Hibernate tidak menjalankan UPDATE dan updatedAt tetap.
            return UserResponse.from(user);
        }
        if (users.existsByEmailAndIdNot(request.email(), userId)) {
            throw new EmailTakenException();
        }
        user.ubahEmail(request.email());
        try {
            // flush sekarang agar pelanggaran UNIQUE muncul di sini, bukan saat commit.
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Dua akun mengganti ke email yang sama bersamaan: keduanya lolos
            // existsByEmailAndIdNot, yang kalah ditolak uk_users_email (pola register).
            if (EmailUnik.dilanggar(e)) {
                throw new EmailTakenException();
            }
            throw e;
        }
        return UserResponse.from(user);
    }

    /**
     * PUT /auth/me/password (PR-3, PR-6, PR-7). Hash baru, password_changed_at, dan token
     * baru memakai satu nilai waktu yang sama (dipotong ke detik), sehingga token baru
     * (iat == password_changed_at) lolos CurrentUser dan token yang terbit pada detik
     * sebelumnya ditolak. Token dibuat di dalam transaksi: bila pembuatannya gagal,
     * penggantian password ikut dibatalkan, jadi klien tidak pernah tertinggal tanpa
     * token yang sah.
     */
    @Transactional
    public LoginResponse gantiPassword(long userId, ChangePasswordRequest request) {
        User user = muat(userId);
        periksaPasswordSaatIni(request.currentPassword(), user);

        // currentPassword sudah terbukti cocok dengan hash dan keduanya paling banyak 72
        // byte, jadi perbandingan teks biasa setara dengan BCrypt, tanpa biaya BCrypt kedua.
        if (request.newPassword().equals(request.currentPassword())) {
            throw new FieldValidationException(
                Map.of("newPassword", "Password baru harus berbeda dari password saat ini"));
        }

        Instant waktu = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        user.gantiPassword(passwordEncoder.encode(request.newPassword()), waktu);
        users.saveAndFlush(user);
        String token = tokenService.buat(user, waktu);
        return LoginResponse.bearer(token, tokenService.masaBerlakuDetik(), UserResponse.from(user));
    }

    /**
     * Pengguna dibaca lagi di transaksi ini. CurrentUser sudah memastikan ia ada, tetapi
     * akun bisa terhapus di antara dua langkah itu; kasus itu dijawab 401 yang sama.
     */
    private User muat(long userId) {
        return users.findById(userId).orElseThrow(UnauthorizedException::new);
    }

    /**
     * PR-3: password saat ini salah → 400 VALIDATION di kolomnya (bukan 401, yang di
     * aplikasi berarti sesi berakhir). Password lebih dari 72 byte tidak mungkin pernah
     * terdaftar, jadi langsung dianggap salah tanpa diserahkan ke BCrypt.
     */
    private void periksaPasswordSaatIni(String currentPassword, User user) {
        boolean bisaValid = currentPassword.getBytes(StandardCharsets.UTF_8).length <= AuthService.BCRYPT_MAX_BYTES;
        if (!bisaValid || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new FieldValidationException(Map.of("currentPassword", "Password saat ini salah"));
        }
    }
}
