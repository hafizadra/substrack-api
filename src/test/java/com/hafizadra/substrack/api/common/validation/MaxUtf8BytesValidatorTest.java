package com.hafizadra.substrack.api.common.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.annotation.Annotation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import jakarta.validation.Payload;

/** Unit test murni (tanpa Spring) untuk batas 72 byte BCrypt (US-01). */
class MaxUtf8BytesValidatorTest {

    private final MaxUtf8BytesValidator validator = new MaxUtf8BytesValidator();

    @BeforeEach
    void batas72Byte() {
        validator.initialize(new MaxUtf8Bytes() {
            @Override
            public int value() {
                return 72;
            }

            @Override
            public String message() {
                return "";
            }

            @Override
            public Class<?>[] groups() {
                return new Class<?>[0];
            }

            @Override
            @SuppressWarnings("unchecked")
            public Class<? extends Payload>[] payload() {
                return new Class[0];
            }

            @Override
            public Class<? extends Annotation> annotationType() {
                return MaxUtf8Bytes.class;
            }
        });
    }

    @Test
    void nullLolosKarenaUrusanNotBlank() {
        assertThat(validator.isValid(null, null)).isTrue();
    }

    @Test
    void ascii72ByteLolos73Ditolak() {
        assertThat(validator.isValid("a".repeat(72), null)).isTrue();
        assertThat(validator.isValid("a".repeat(73), null)).isFalse();
    }

    @Test
    void hurufBeraksenDihitungDuaByte() {
        // "é" = 2 byte UTF-8: 36 huruf = 72 byte, 37 huruf = 74 byte.
        assertThat(validator.isValid("é".repeat(36), null)).isTrue();
        assertThat(validator.isValid("é".repeat(37), null)).isFalse();
    }

    @Test
    void emojiDihitungEmpatByte() {
        // 18 emoji = 72 byte walau hanya 36 unit UTF-16.
        assertThat(validator.isValid("😀".repeat(18), null)).isTrue();
        assertThat(validator.isValid("a" + "😀".repeat(18), null)).isFalse();
    }
}
