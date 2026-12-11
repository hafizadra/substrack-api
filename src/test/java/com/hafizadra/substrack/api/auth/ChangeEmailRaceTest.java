package com.hafizadra.substrack.api.auth;

import static com.hafizadra.substrack.api.auth.AkunUji.body;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.hafizadra.substrack.api.user.UserRepository;

/**
 * US-17 PR-4 (architecture 7.5.3): dua akun mengganti ke email yang sama bersamaan.
 * Keduanya lolos existsByEmailAndIdNot, lalu yang kalah ditolak uk_users_email. Balapan
 * itu dibuat pasti dengan membuat pemeriksaan awal selalu menjawab "belum dipakai";
 * hasilnya harus 409 EMAIL_TAKEN, bukan 500.
 *
 * <p>Kelas terpisah karena spy mengubah bean repository untuk semua test di kelasnya.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ChangeEmailRaceTest {

    @Autowired
    private MockMvc mockMvc;

    /** Repository asli; hanya existsByEmailAndIdNot yang jawabannya diatur. */
    @MockitoSpyBean
    private UserRepository users;

    @Test
    void emailDiambilAkunLainDiTengahProsesDijawab409() throws Exception {
        AkunUji.Akun akun = AkunUji.daftarDanMasuk(mockMvc, "balapan-a@mail.com", "rahasia-uji-3301");
        AkunUji.daftarDanMasuk(mockMvc, "balapan-b@mail.com", "rahasia-uji-3302");
        doReturn(false).when(users).existsByEmailAndIdNot(anyString(), anyLong());

        mockMvc.perform(put("/api/v1/auth/me/email")
                .header(HttpHeaders.AUTHORIZATION, akun.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("email", "balapan-b@mail.com", "currentPassword", "rahasia-uji-3301")))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"))
            .andExpect(jsonPath("$.detail").value("Email sudah digunakan"));
    }
}
