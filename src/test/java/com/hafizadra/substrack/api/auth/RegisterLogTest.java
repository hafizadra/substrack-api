package com.hafizadra.substrack.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-01: password tidak pernah tercetak di log aplikasi.
 *
 * <p>Kelas terpisah dari RegisterTest karena MockMvc (alat test, bukan aplikasi)
 * mencetak ulang body request, termasuk password, bila ada test yang gagal. Di sini
 * cetakan itu dimatikan supaya yang diperiksa hanya log aplikasi pada level
 * sebenarnya (INFO).
 */
@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class RegisterLogTest {

    private static final String PASSWORD = "rahasia-uji-8137";
    private static final String PASSWORD_PENDEK = "rhs-7ch";

    @Autowired
    private MockMvc mockMvc;

    private void daftar(String email, String password, int statusDiharapkan) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
            .andExpect(status().is(statusDiharapkan));
    }

    @Test
    void passwordTidakMunculDiLog(CapturedOutput output) throws Exception {
        daftar("budi@mail.com", PASSWORD, 201);
        daftar("budi@mail.com", PASSWORD, 409);
        daftar("bukan-email", PASSWORD_PENDEK, 400);

        assertThat(output.getAll())
            .doesNotContain(PASSWORD)
            .doesNotContain(PASSWORD_PENDEK);
    }
}
