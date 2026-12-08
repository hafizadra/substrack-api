package com.hafizadra.substrack.api.user;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    /** Email dibandingkan persis; pemanggil wajib mengirim email yang sudah dinormalisasi. */
    boolean existsByEmail(String email);

    /** Dipakai login; email harus sudah dinormalisasi seperti di atas. */
    Optional<User> findByEmail(String email);
}
