package com.hafizadra.substrack.api.common;

import java.net.URI;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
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
import tools.jackson.core.JacksonException;
import tools.jackson.core.exc.InputCoercionException;
import tools.jackson.databind.exc.MismatchedInputException;

/**
 * Mengubah exception menjadi ProblemDetail (RFC 9457) ditambah {@code code} dan,
 * untuk kesalahan validasi, {@code errors} berisi satu pesan per kolom. Nilai yang
 * ditolak tidak pernah ikut dikirim, supaya password tidak terpantul di response.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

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
        return validasi(request, errors);
    }

    /** Kesalahan validasi dari Service; formatnya sama persis dengan kesalahan @Valid. */
    @ExceptionHandler(FieldValidationException.class)
    ResponseEntity<ProblemDetail> validasiService(FieldValidationException e, HttpServletRequest request) {
        return validasi(request, new TreeMap<>(e.getErrors()));
    }

    /**
     * Body yang gagal dibaca Jackson. Bila penyebabnya satu kolom bertipe salah (enum
     * huruf kecil, tanggal bukan YYYY-MM-DD, angka pecahan untuk uang), jawabannya
     * VALIDATION dengan nama kolom itu, supaya aplikasi bisa menandai isian yang salah.
     * JSON yang rusak tetap MALFORMED_REQUEST. Nilai yang ditolak tidak ikut dikirim.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDetail> bodyTidakTerbaca(HttpMessageNotReadableException e, HttpServletRequest request) {
        JacksonException tipeSalah = penyebabTipeSalah(e);
        if (tipeSalah != null && !tipeSalah.getPath().isEmpty()) {
            String kolom = tipeSalah.getPath().getLast().getPropertyName();
            if (kolom != null) {
                return validasi(request, Map.of(kolom, pesanTipe(targetType(tipeSalah))));
            }
        }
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

    /**
     * Database menolak data dengan cara yang tidak diterjemahkan Service. Ini kesalahan
     * server (validasi yang terlewat), jadi 500, tetapi tetap ProblemDetail berbahasa
     * Indonesia. Tanpa handler ini Spring meneruskannya ke /error, yang menjawab dengan
     * format bawaan berbahasa Inggris. Isi data tidak dicatat, hanya jenis kesalahannya.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> integritasData(DataIntegrityViolationException e, HttpServletRequest request) {
        log.error("Database menolak data di {}: {}", request.getRequestURI(), e.getMostSpecificCause().getClass().getName());
        return ResponseEntity.of(problem(request, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
            "Kesalahan server", "Terjadi kesalahan di server. Coba lagi nanti.")).build();
    }

    private static ResponseEntity<ProblemDetail> validasi(HttpServletRequest request, Map<String, String> errors) {
        ProblemDetail problem = problem(request, HttpStatus.BAD_REQUEST, "VALIDATION",
            "Data tidak valid", "Periksa kembali isian yang ditandai.");
        problem.setProperty("errors", errors);
        return ResponseEntity.of(problem).build();
    }

    /** Kesalahan tipe satu nilai, dicari di rantai penyebab. Null bila JSON-nya sendiri rusak. */
    private static JacksonException penyebabTipeSalah(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof MismatchedInputException || t instanceof InputCoercionException) {
                return (JacksonException) t;
            }
        }
        return null;
    }

    private static Class<?> targetType(JacksonException e) {
        return switch (e) {
            case MismatchedInputException m -> m.getTargetType();
            case InputCoercionException c -> c.getTargetType();
            default -> null;
        };
    }

    private static String pesanTipe(Class<?> tipe) {
        if (tipe == null) {
            return "Format nilai tidak valid.";
        }
        if (tipe.isEnum()) {
            String pilihan = Arrays.stream(tipe.getEnumConstants())
                .map(Object::toString)
                .collect(Collectors.joining(", "));
            return "Nilai harus salah satu dari " + pilihan + ".";
        }
        if (tipe == LocalDate.class) {
            return "Tanggal harus berformat YYYY-MM-DD.";
        }
        if (tipe == Integer.class || tipe == int.class || tipe == Long.class || tipe == long.class) {
            return "Harus berupa bilangan bulat.";
        }
        if (tipe == Boolean.class || tipe == boolean.class) {
            return "Nilai harus true atau false.";
        }
        return "Format nilai tidak valid.";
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
