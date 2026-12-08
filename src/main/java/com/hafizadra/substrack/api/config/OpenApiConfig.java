package com.hafizadra.substrack.api.config;

import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;

/**
 * Judul dan deskripsi halaman Swagger UI, ditambah skema "Bearer JWT" yang
 * memunculkan tombol Authorize. Endpoint yang butuh login menandai dirinya dengan
 * @SecurityRequirement(name = BEARER), sehingga Swagger mengirim header
 * Authorization hanya ke endpoint itu.
 */
@Configuration
@OpenAPIDefinition(info = @Info(
    title = "SubsTrack API",
    version = "1.0",
    description = """
        Backend aplikasi mobile SubsTrack: akun pengguna dan penyimpanan langganan untuk \
        sinkronisasi.

        **Cara mencoba:** jalankan *Auth → register*, lalu *Auth → login* (contoh body sudah \
        terisi), salin `accessToken`, tekan **Authorize**, dan tempel token tanpa kata \
        `Bearer`. Endpoint bergembok kini bisa dicoba.

        **Format data:** uang berupa bilangan bulat rupiah (`54990`), tanggal `"YYYY-MM-DD"`, \
        enum huruf besar (`MONTHLY`, `ACTIVE`). Error memakai ProblemDetail (RFC 9457) \
        ditambah `code` dan `errors` per kolom, pesan berbahasa Indonesia."""))
@SecurityScheme(
    name = OpenApiConfig.BEARER,
    type = SecuritySchemeType.HTTP,
    scheme = "bearer",
    bearerFormat = "JWT",
    description = "Tempel accessToken dari POST /api/v1/auth/login (tanpa kata \"Bearer\").")
public class OpenApiConfig {

    public static final String BEARER = "bearerAuth";
}
