package com.hafizadra.substrack.api.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

/**
 * Unit test aturan pencabutan token (US-17 AC3, architecture 7.5.4) tanpa Spring:
 * token dicabut bila iat lebih awal dari password_changed_at yang dipotong ke detik.
 */
class CurrentUserTokenDicabutTest {

    private static final Instant T = Instant.parse("2026-12-11T10:00:00Z");

    @Test
    void belumPernahGantiPasswordTidakPernahDicabut() {
        // R1: semua baris lama setelah V3, termasuk akun demo.
        assertThat(CurrentUser.tokenDicabut(T, null)).isFalse();
        assertThat(CurrentUser.tokenDicabut(null, null)).isFalse();
    }

    @Test
    void iatSebelumPenggantianDicabut() {
        assertThat(CurrentUser.tokenDicabut(T.minusSeconds(1), T)).isTrue();
    }

    @Test
    void iatSamaDenganPenggantianTidakDicabut() {
        assertThat(CurrentUser.tokenDicabut(T, T)).isFalse();
    }

    @Test
    void iatSesudahPenggantianTidakDicabut() {
        assertThat(CurrentUser.tokenDicabut(T.plusSeconds(1), T)).isFalse();
    }

    /** K1: milidetik pada password_changed_at diabaikan. */
    @Test
    void milidetikPenggantianDiabaikan() {
        assertThat(CurrentUser.tokenDicabut(T, T.plusMillis(999))).isFalse();
        assertThat(CurrentUser.tokenDicabut(T.minusSeconds(1), T.plusMillis(999))).isTrue();
    }

    /** K2: token tanpa iat tidak bisa dibuktikan terbit sesudah penggantian. */
    @Test
    void tanpaIatDicabutBilaPasswordPernahDiganti() {
        assertThat(CurrentUser.tokenDicabut(null, T)).isTrue();
    }
}
