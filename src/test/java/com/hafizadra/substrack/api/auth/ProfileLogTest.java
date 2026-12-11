package com.hafizadra.substrack.api.auth;

import static com.hafizadra.substrack.api.auth.AkunUji.body;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-17 (P.1.2): password saat ini dan password baru tidak pernah tercetak di log
 * aplikasi, pada request yang berhasil maupun gagal. Cetakan MockMvc dimatikan (pola
 * RegisterLogTest), supaya yang diperiksa hanya log aplikasi.
 */
@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class ProfileLogTest {

    private static final String PASSWORD = "rahasia-log-5101";
    private static final String PASSWORD_BARU = "rahasia-log-5102";
    private static final String PASSWORD_SALAH = "rahasia-log-5103";
    private static final String PASSWORD_PENDEK = "rl-5104";

    @Autowired
    private MockMvc mockMvc;

    private void kirim(String url, String bearer, String isi, int statusDiharapkan) throws Exception {
        mockMvc.perform(put(url).header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(isi))
            .andExpect(status().is(statusDiharapkan));
    }

    @Test
    void passwordTidakMunculDiLog(CapturedOutput output) throws Exception {
        AkunUji.Akun akun = AkunUji.daftarDanMasuk(mockMvc, "log-profil@mail.com", PASSWORD);
        AkunUji.daftarDanMasuk(mockMvc, "log-lain@mail.com", "rahasia-log-5105");
        String email = "/api/v1/auth/me/email";
        String password = "/api/v1/auth/me/password";

        kirim(email, akun.bearer(), body("email", "log-baru@mail.com", "currentPassword", PASSWORD_SALAH), 400);
        kirim(email, akun.bearer(), body("email", "bukan-email", "currentPassword", PASSWORD_SALAH), 400);
        kirim(email, akun.bearer(), body("email", "log-lain@mail.com", "currentPassword", PASSWORD), 409);
        kirim(email, akun.bearer(), body("email", "log-baru@mail.com", "currentPassword", PASSWORD), 200);
        kirim(password, akun.bearer(), body("currentPassword", PASSWORD_SALAH, "newPassword", PASSWORD_BARU), 400);
        kirim(password, akun.bearer(), body("currentPassword", PASSWORD, "newPassword", PASSWORD_PENDEK), 400);
        kirim(password, akun.bearer(), body("currentPassword", PASSWORD, "newPassword", PASSWORD_BARU), 200);

        assertThat(output.getAll())
            .doesNotContain(PASSWORD)
            .doesNotContain(PASSWORD_BARU)
            .doesNotContain(PASSWORD_SALAH)
            .doesNotContain(PASSWORD_PENDEK);
    }
}
