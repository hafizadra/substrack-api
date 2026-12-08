package com.hafizadra.substrack.api.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** B.1.4: aplikasi menolak start bila SUBSTRACK_JWT_SECRET kosong atau kurang dari 256 bit. */
class JwtConfigTest {

    @Test
    void rahasiaKosongDitolak() {
        assertThatThrownBy(() -> JwtConfig.kunciHs256(null))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("belum diisi");
        assertThatThrownBy(() -> JwtConfig.kunciHs256("   "))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("belum diisi");
    }

    @Test
    void rahasia31ByteDitolakTanpaMenampilkanNilainya() {
        String rahasia = "k".repeat(31);
        assertThatThrownBy(() -> JwtConfig.kunciHs256(rahasia))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("minimal 32 byte")
            .message().doesNotContain(rahasia);
    }

    @Test
    void rahasia32ByteDiterima() {
        assertThat(JwtConfig.kunciHs256("k".repeat(32)).getEncoded()).hasSize(32);
    }

    @Test
    void panjangDihitungDalamByteUtf8() {
        // 8 emoji = 16 karakter Java tetapi 32 byte UTF-8, jadi diterima.
        assertThat(JwtConfig.kunciHs256("😀".repeat(8)).getEncoded()).hasSize(32);
    }

    @Test
    void toStringPropertiesMenyembunyikanRahasia() {
        String rahasia = "k".repeat(40);
        assertThat(new JwtProperties(rahasia, "substrack-api", null).toString())
            .doesNotContain(rahasia)
            .contains("secret=***");
    }
}
