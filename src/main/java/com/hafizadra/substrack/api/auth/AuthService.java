package com.hafizadra.substrack.api.auth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hafizadra.substrack.api.user.User;
import com.hafizadra.substrack.api.user.UserRepository;
import com.hafizadra.substrack.api.user.UserResponse;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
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

    private static boolean melanggarEmailUnik(DataIntegrityViolationException e) {
        String message = e.getMostSpecificCause().getMessage();
        return message != null && message.contains("uk_users_email");
    }
}
