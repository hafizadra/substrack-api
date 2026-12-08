package com.hafizadra.substrack.api.common.validation;

import static java.lang.annotation.ElementType.ANNOTATION_TYPE;
import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.ElementType.PARAMETER;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/**
 * Batas panjang teks dalam byte UTF-8, bukan karakter. Dipakai untuk password karena
 * BCrypt hanya membaca 72 byte pertama dan Spring Security menolak yang lebih panjang
 * dengan exception (yang tanpa validasi ini akan menjadi error 500).
 * Nilai null dianggap lolos; kewajiban diisi urusan @NotBlank.
 */
@Documented
@Constraint(validatedBy = MaxUtf8BytesValidator.class)
@Target({FIELD, METHOD, PARAMETER, ANNOTATION_TYPE})
@Retention(RUNTIME)
public @interface MaxUtf8Bytes {

    int value();

    String message() default "Teks terlalu panjang";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
