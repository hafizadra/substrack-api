package com.hafizadra.substrack.api.common;

import org.springframework.http.HttpStatus;

/**
 * Permintaan tanpa token, atau dengan token yang tidak valid atau kedaluwarsa.
 * Satu pesan untuk semua penyebab: aplikasi menanganinya sama (kembali ke layar
 * login), dan klien tidak diberi tahu bagian token mana yang salah.
 */
public class UnauthorizedException extends ApiException {

    public UnauthorizedException() {
        super(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Sesi tidak valid atau sudah berakhir. Silakan masuk kembali.");
    }
}
