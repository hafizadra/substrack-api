package com.hafizadra.substrack.api.auth;

import org.springframework.dao.DataIntegrityViolationException;

/**
 * Mengenali pelanggaran UNIQUE uk_users_email. Dipakai register (B.1.3) dan ganti email
 * (US-17, P.1.2): dua request bersamaan bisa sama-sama lolos pemeriksaan "email sudah
 * ada?", lalu yang kalah ditolak database. Pelanggaran constraint lain tidak dikenali
 * di sini, supaya tetap dilempar dan menjadi 500.
 */
final class EmailUnik {

    private EmailUnik() {
    }

    static boolean dilanggar(DataIntegrityViolationException e) {
        String message = e.getMostSpecificCause().getMessage();
        return message != null && message.contains("uk_users_email");
    }
}
