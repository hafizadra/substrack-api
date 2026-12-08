package com.hafizadra.substrack.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

/**
 * US-01 AC3 (masuk) lewat HTTP: POST /api/v1/auth/login. Setiap test berjalan dalam
 * transaksi yang di-rollback.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LoginTest {

    private static final String URL = "/api/v1/auth/login";
    private static final String EMAIL = "budi@mail.com";
    private static final String PASSWORD = "rahasia-uji-8137";

    @Autowired
    private MockMvc mockMvc;

    /** Bean asli yang dibungkus, supaya jumlah pemanggilan BCrypt bisa dihitung. */
    @MockitoSpyBean
    private PasswordEncoder passwordEncoder;

    private final JsonMapper json = JsonMapper.builder().build();

    @BeforeEach
    void daftarkanAkun() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(EMAIL, PASSWORD)))
            .andExpect(status().isCreated());
        clearInvocations(passwordEncoder);
    }

    private static String body(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private ResultActions masuk(String email, String password) throws Exception {
        return mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body(email, password)));
    }

    private String tokenDari(ResultActions hasil) throws Exception {
        String isi = hasil.andReturn().getResponse().getContentAsString();
        return json.readTree(isi).get("accessToken").asString();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> bagianToken(String token, int indeks) {
        byte[] bytes = Base64.getUrlDecoder().decode(token.split("\\.")[indeks]);
        return json.readValue(bytes, Map.class);
    }

    // ---------- berhasil ----------

    @Test
    void loginBerhasilMengembalikanTokenDanProfil() throws Exception {
        masuk(EMAIL, PASSWORD)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").isString())
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.expiresIn").value(604800))
            .andExpect(jsonPath("$.user.id").isNumber())
            .andExpect(jsonPath("$.user.email").value(EMAIL))
            .andExpect(jsonPath("$.user.role").value("USER"))
            .andExpect(jsonPath("$.user.passwordHash").doesNotExist());
    }

    @Test
    void emailLoginDinormalisasi() throws Exception {
        masuk("  Budi@Mail.COM ", PASSWORD)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.user.email").value(EMAIL));
    }

    // ---------- gagal (US-01 AC3) ----------

    @Test
    void passwordSalahDitolakDenganPesan() throws Exception {
        masuk(EMAIL, "password-salah-123")
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.instance").value(URL))
            .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
            .andExpect(jsonPath("$.title").value("Email atau password salah"))
            .andExpect(jsonPath("$.detail").value("Email atau password salah"));
    }

    @Test
    void passwordSalahDanEmailTidakTerdaftarMenghasilkanResponsIdentik() throws Exception {
        // US-01 AC3: keberadaan akun tidak boleh bisa ditebak dari respons.
        MockHttpServletResponse salahPassword = masuk(EMAIL, "password-salah-123").andReturn().getResponse();
        MockHttpServletResponse tidakTerdaftar = masuk("tidak-ada@mail.com", "password-salah-123")
            .andReturn().getResponse();

        assertThat(tidakTerdaftar.getStatus()).isEqualTo(salahPassword.getStatus()).isEqualTo(401);
        assertThat(tidakTerdaftar.getContentType()).isEqualTo(salahPassword.getContentType());
        assertThat(tidakTerdaftar.getContentAsString()).isEqualTo(salahPassword.getContentAsString());
    }

    @Test
    void emailTidakTerdaftarTetapMenjalankanBCrypt() throws Exception {
        // US-01 AC3: waktu respons setara karena BCrypt dijalankan tepat sekali di
        // kedua kasus. Menghitung pemanggilan lebih stabil daripada mengukur milidetik.
        masuk("tidak-ada@mail.com", PASSWORD).andExpect(status().isUnauthorized());
        verify(passwordEncoder, times(1)).matches(anyString(), anyString());

        clearInvocations(passwordEncoder);
        masuk(EMAIL, "password-salah-123").andExpect(status().isUnauthorized());
        verify(passwordEncoder, times(1)).matches(anyString(), anyString());
    }

    @Test
    void emailFormatSalahDijawabSamaSepertiKredensialSalah() throws Exception {
        masuk("bukan-email", PASSWORD)
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void passwordLebihDari72ByteDijawab401Bukan500() throws Exception {
        String password = "a" + "😀".repeat(18);
        assertThat(password.getBytes(StandardCharsets.UTF_8)).hasSize(73);

        masuk(EMAIL, password)
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        verify(passwordEncoder, times(1)).matches(anyString(), anyString());
    }

    @Test
    void emailAtauPasswordKosongDitolak400() throws Exception {
        masuk("  ", "")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors.email").value("Email wajib diisi"))
            .andExpect(jsonPath("$.errors.password").value("Password wajib diisi"));
    }

    @Test
    void loginTetapBerhasilWalauMembawaTokenKedaluwarsa() throws Exception {
        // Keputusan C: header Authorization diabaikan di login dan register, supaya
        // token lama di aplikasi tidak menghalangi login ulang.
        String tokenRusak = "Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.tandatangan-palsu";
        mockMvc.perform(post(URL)
                .header(HttpHeaders.AUTHORIZATION, tokenRusak)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(EMAIL, PASSWORD)))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/register")
                .header(HttpHeaders.AUTHORIZATION, tokenRusak)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("ani@mail.com", PASSWORD)))
            .andExpect(status().isCreated());
    }

    // ---------- isi token ----------

    @Test
    void tokenTidakMemuatEmailAtauPassword() throws Exception {
        String token = tokenDari(masuk(EMAIL, PASSWORD).andExpect(status().isOk()));
        Map<String, Object> klaim = bagianToken(token, 1);

        assertThat(klaim).containsOnlyKeys("sub", "role", "iss", "iat", "exp");
        assertThat(klaim.get("role")).isEqualTo("USER");
        assertThat(klaim.get("iss")).isEqualTo("substrack-api");

        String payload = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]), StandardCharsets.UTF_8);
        assertThat(payload).doesNotContain(EMAIL).doesNotContain(PASSWORD).doesNotContain("$2a$");
    }

    @Test
    void tokenBerlakuTujuhHariDenganHs256() throws Exception {
        String isi = masuk(EMAIL, PASSWORD).andReturn().getResponse().getContentAsString();
        String token = json.readTree(isi).get("accessToken").asString();
        long userId = json.readTree(isi).get("user").get("id").asLong();

        Map<String, Object> header = bagianToken(token, 0);
        Map<String, Object> klaim = bagianToken(token, 1);

        assertThat(header.get("alg")).isEqualTo("HS256");
        assertThat(klaim.get("sub")).isEqualTo(String.valueOf(userId));
        long iat = ((Number) klaim.get("iat")).longValue();
        long exp = ((Number) klaim.get("exp")).longValue();
        assertThat(exp - iat).isEqualTo(7 * 24 * 60 * 60);
    }

    // ---------- password tidak bocor ----------

    @Test
    void passwordLoginTidakMunculDiResponse() throws Exception {
        String sukses = masuk(EMAIL, PASSWORD).andReturn().getResponse().getContentAsString();
        String gagal = masuk(EMAIL, "password-salah-123").andReturn().getResponse().getContentAsString();

        assertThat(sukses).doesNotContain(PASSWORD).doesNotContain("$2a$");
        assertThat(gagal).doesNotContain("password-salah-123");
    }

    @Test
    void toStringRequestMenyembunyikanPassword() {
        assertThat(new LoginRequest(EMAIL, PASSWORD).toString())
            .doesNotContain(PASSWORD)
            .contains("password=***");
    }
}
