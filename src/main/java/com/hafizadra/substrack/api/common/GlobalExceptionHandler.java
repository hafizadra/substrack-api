package com.hafizadra.substrack.api.common;

import java.net.URI;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Mengubah exception menjadi ProblemDetail (RFC 9457) ditambah {@code code} dan,
 * untuk kesalahan validasi, {@code errors} berisi satu pesan per kolom. Nilai yang
 * ditolak tidak pernah ikut dikirim, supaya password tidak terpantul di response.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Bila satu kolom melanggar beberapa aturan, pesan yang dipilih mengikuti urutan
     * ini (wajib diisi dulu, lalu panjang, lalu format) agar hasilnya selalu sama.
     */
    private static final List<String> URUTAN_ATURAN =
        List.of("NotNull", "NotBlank", "Size", "Email", "MaxUtf8Bytes");

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> validasiGagal(MethodArgumentNotValidException e, HttpServletRequest request) {
        Map<String, String> errors = new TreeMap<>();
        e.getBindingResult().getFieldErrors().stream()
            .sorted(Comparator.comparingInt(GlobalExceptionHandler::peringkat))
            .forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));

        ProblemDetail problem = problem(request, HttpStatus.BAD_REQUEST, "VALIDATION",
            "Data tidak valid", "Periksa kembali isian yang ditandai.");
        problem.setProperty("errors", errors);
        return ResponseEntity.of(problem).build();
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDetail> bodyTidakTerbaca(HttpMessageNotReadableException e, HttpServletRequest request) {
        return ResponseEntity.of(problem(request, HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST",
            "Format permintaan tidak valid", "Body harus berupa JSON yang valid.")).build();
    }

    /**
     * Parameter URL yang tipenya salah, misalnya {@code ?active=abc}. Tanpa handler ini
     * Spring meneruskannya ke /error, yang wajib token, sehingga klien bisa menerima
     * 401 padahal kesalahannya di parameter. Nilai yang ditolak tidak ikut dikirim.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ProblemDetail> tipeParameterSalah(MethodArgumentTypeMismatchException e,
            HttpServletRequest request) {
        String pesan = (e.getRequiredType() == boolean.class || e.getRequiredType() == Boolean.class)
            ? "Nilai harus true atau false."
            : "Format nilai tidak valid.";
        ProblemDetail problem = problem(request, HttpStatus.BAD_REQUEST, "VALIDATION",
            "Data tidak valid", "Periksa kembali isian yang ditandai.");
        problem.setProperty("errors", Map.of(e.getName(), pesan));
        return ResponseEntity.of(problem).build();
    }

    /**
     * 401 karena token: dari filter keamanan (lewat ProblemAuthenticationEntryPoint)
     * maupun dari service. RFC 6750 meminta header WWW-Authenticate menyebut skema
     * Bearer; dipasang di sini supaya kedua jalur itu sama persis.
     */
    @ExceptionHandler(UnauthorizedException.class)
    ResponseEntity<ProblemDetail> tidakTerautentikasi(UnauthorizedException e, HttpServletRequest request) {
        return ResponseEntity.status(e.getStatus())
            .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
            .body(problem(request, e.getStatus(), e.getCode(), e.getMessage(), e.getMessage()));
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ProblemDetail> kesalahanBisnis(ApiException e, HttpServletRequest request) {
        return ResponseEntity.of(problem(request, e.getStatus(), e.getCode(), e.getMessage(), e.getMessage())).build();
    }

    private static ProblemDetail problem(HttpServletRequest request, HttpStatus status, String code,
            String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", code);
        return problem;
    }

    private static int peringkat(FieldError error) {
        int index = URUTAN_ATURAN.indexOf(error.getCode());
        return index < 0 ? URUTAN_ATURAN.size() : index;
    }
}
