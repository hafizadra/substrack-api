package com.hafizadra.substrack.api.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.annotation.Annotation;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * US-17 (P.1.2): aturan email dan password baru sama persis dengan register (US-01), dan
 * password tidak pernah tercetak lewat toString. Bila aturan register diubah, test
 * refleksi ini gagal sampai aturan profil ikut diubah.
 */
class ProfileRequestTest {

    private static Set<Annotation> anotasi(Class<?> tipe, String kolom) throws NoSuchFieldException {
        return Set.of(tipe.getDeclaredField(kolom).getAnnotations());
    }

    @Test
    void aturanEmailBaruSamaDenganRegister() throws Exception {
        assertThat(anotasi(ChangeEmailRequest.class, "email"))
            .isNotEmpty()
            .isEqualTo(anotasi(RegisterRequest.class, "email"));
    }

    @Test
    void aturanPasswordBaruSamaDenganRegister() throws Exception {
        assertThat(anotasi(ChangePasswordRequest.class, "newPassword"))
            .hasSize(3)
            .isEqualTo(anotasi(RegisterRequest.class, "password"));
    }

    @Test
    void toStringMenyembunyikanPassword() {
        String email = new ChangeEmailRequest("baru@mail.com", "rahasia-lama-1").toString();
        String password = new ChangePasswordRequest("rahasia-lama-1", "rahasia-baru-2").toString();

        assertThat(email).contains("baru@mail.com").doesNotContain("rahasia-lama-1");
        assertThat(password).doesNotContain("rahasia-lama-1").doesNotContain("rahasia-baru-2");
    }
}
