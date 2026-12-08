package com.hafizadra.substrack.api.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

/**
 * Jawaban handler untuk kasus yang tidak bisa dipicu lewat HTTP tanpa merusak data:
 * pelanggaran database yang tidak dikenali Service (B.1.7).
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/subscriptions");

    @Test
    void pelanggaranDatabaseTakDikenalMenjadi500ProblemDetailBahasaIndonesia() {
        var e = new DataIntegrityViolationException("gagal",
            new SQLException("Check constraint 'chk_subscriptions_version' is violated."));

        ResponseEntity<ProblemDetail> jawaban = handler.integritasData(e, request);

        assertThat(jawaban.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        ProblemDetail body = jawaban.getBody();
        assertThat(body).isNotNull();
        assertThat(body.getProperties()).containsEntry("code", "INTERNAL_ERROR");
        assertThat(body.getDetail()).isEqualTo("Terjadi kesalahan di server. Coba lagi nanti.");
        assertThat(body.getInstance()).hasToString("/api/v1/subscriptions");
        // Pesan MySQL (yang bisa memuat nilai data) tidak ikut dikirim.
        assertThat(body.toString()).doesNotContain("chk_subscriptions_version");
    }

    @Test
    void validasiServiceMemakaiFormatYangSamaDenganValid() {
        ResponseEntity<ProblemDetail> jawaban =
            handler.validasiService(new FieldValidationException(Map.of("priceIdr", "pesan")), request);

        assertThat(jawaban.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(jawaban.getBody().getProperties())
            .containsEntry("code", "VALIDATION")
            .containsEntry("errors", Map.of("priceIdr", "pesan"));
        assertThat(jawaban.getBody().getDetail()).isEqualTo("Periksa kembali isian yang ditandai.");
    }
}
