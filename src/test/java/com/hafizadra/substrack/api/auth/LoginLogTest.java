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
 * US-01: password login tidak pernah tercetak di log aplikasi. Kelas terpisah dengan
 * cetakan MockMvc dimatikan, alasannya sama dengan RegisterLogTest.
 */
@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class LoginLogTest {

    private static final String PASSWORD = "rahasia-uji-8137";
    private static final String PASSWORD_SALAH = "salah-uji-5521";

    @Autowired
    private MockMvc mockMvc;

    private void kirim(String url, String email, String password, int statusDiharapkan) throws Exception {
        mockMvc.perform(post(url)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
            .andExpect(status().is(statusDiharapkan));
    }

    @Test
    void passwordLoginTidakMunculDiLog(CapturedOutput output) throws Exception {
        kirim("/api/v1/auth/register", "budi@mail.com", PASSWORD, 201);
        kirim("/api/v1/auth/login", "budi@mail.com", PASSWORD, 200);
        kirim("/api/v1/auth/login", "budi@mail.com", PASSWORD_SALAH, 401);
        kirim("/api/v1/auth/login", "tidak-ada@mail.com", PASSWORD_SALAH, 401);

        assertThat(output.getAll())
            .doesNotContain(PASSWORD)
            .doesNotContain(PASSWORD_SALAH);
    }
}
