package com.hafizadra.substrack.api.user;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    /** Email dibandingkan persis; pemanggil wajib mengirim email yang sudah dinormalisasi. */
    boolean existsByEmail(String email);
}
