package com.hafizadra.substrack.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-01 (daftar akun) lewat HTTP: POST /api/v1/auth/register. Setiap test berjalan
 * dalam transaksi yang di-rollback, jadi email yang sama boleh dipakai antar-test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RegisterTest {

    private static final String URL = "/api/v1/auth/register";
    private static final String PASSWORD = "rahasia-uji-8137";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private ResultActions daftar(String json) throws Exception {
        return mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions daftar(String email, String password) throws Exception {
        return daftar(json(email, password));
    }

    /** JSON dibuat manual supaya emoji dan spasi terkirim apa adanya. */
    private static String json(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private Map<String, Object> barisUser(String email) {
        return jdbc.queryForMap("SELECT * FROM users WHERE email = ?", email);
    }

    private Instant waktu(String kolom, String email) {
        return jdbc.queryForObject("SELECT " + kolom + " FROM users WHERE email = ?", Timestamp.class, email)
            .toInstant();
    }

    // ---------- berhasil ----------

    @Test
    void registerBerhasilMengembalikan201DanProfil() throws Exception {
        // US-01 AC1: email baru + password minimal 8 karakter → akun dibuat, tanpa token.
        daftar("budi@mail.com", PASSWORD)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").isNumber())
            .andExpect(jsonPath("$.email").value("budi@mail.com"))
            .andExpect(jsonPath("$.role").value("USER"))
            .andExpect(jsonPath("$.createdAt").isString())
            .andExpect(jsonPath("$.password").doesNotExist())
            .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void emailDisimpanHurufKecilDanTanpaSpasi() throws Exception {
        daftar("  Budi@Mail.COM  ", PASSWORD)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.email").value("budi@mail.com"));

        assertThat(barisUser("budi@mail.com").get("email")).isEqualTo("budi@mail.com");
    }

    @Test
    void passwordDisimpanSebagaiHashBCrypt() throws Exception {
        daftar("budi@mail.com", PASSWORD).andExpect(status().isCreated());

        String hash = (String) barisUser("budi@mail.com").get("password_hash");
        assertThat(hash).startsWith("$2").isNotEqualTo(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, hash)).isTrue();
    }

    @Test
    void waktuDibuatDiisiUtc() throws Exception {
        Instant sebelum = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        daftar("budi@mail.com", PASSWORD).andExpect(status().isCreated());
        Instant sesudah = Instant.now();

        // Sesi JDBC berzona UTC, jadi DATETIME dibaca sebagai waktu UTC.
        Instant createdAt = waktu("created_at", "budi@mail.com");
        Instant updatedAt = waktu("updated_at", "budi@mail.com");

        assertThat(createdAt).isEqualTo(updatedAt);
        assertThat(createdAt).isBetween(sebelum, sesudah);
        assertThat(createdAt.getNano() % 1_000_000).isZero();
    }

    // ---------- email ganda (US-01) ----------

    @Test
    void emailGandaDitolakDenganPesan() throws Exception {
        daftar("budi@mail.com", PASSWORD).andExpect(status().isCreated());

        daftar("budi@mail.com", "password-lain-123")
            .andExpect(status().isConflict())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(409))
            .andExpect(jsonPath("$.instance").value(URL))
            .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"))
            .andExpect(jsonPath("$.title").value("Email sudah digunakan"))
            .andExpect(jsonPath("$.detail").value("Email sudah digunakan"));
    }

    @Test
    void emailGandaBedaHurufDitolak() throws Exception {
        daftar("Budi@mail.com", PASSWORD).andExpect(status().isCreated());

        daftar("budi@mail.com", PASSWORD)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
    }

    @Test
    void emailGandaDenganSpasiDitolak() throws Exception {
        daftar("budi@mail.com", PASSWORD).andExpect(status().isCreated());

        daftar(" budi@mail.com", PASSWORD)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
    }

    // ---------- validasi email ----------

    @Test
    void emailFormatSalahDitolak() throws Exception {
        daftar("budi-mail.com", PASSWORD)
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.title").value("Data tidak valid"))
            .andExpect(jsonPath("$.instance").value(URL))
            .andExpect(jsonPath("$.errors.email").value("Format email tidak valid"))
            .andExpect(jsonPath("$.errors.password").doesNotExist());
    }

    @Test
    void emailKosongDitolak() throws Exception {
        daftar("   ", PASSWORD)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors.email").value("Email wajib diisi"));
    }

    @Test
    void emailTidakDikirimDitolak() throws Exception {
        // Email null tidak boleh menjadi NullPointerException atau MALFORMED_REQUEST.
        daftar("{\"password\":\"" + PASSWORD + "\"}")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors.email").value("Email wajib diisi"));
    }

    @Test
    void emailLebihDari254KarakterDitolak() throws Exception {
        String email = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(62) + ".id";
        assertThat(email).hasSizeGreaterThan(254);

        daftar(email, PASSWORD)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.email").value("Email maksimal 254 karakter"));
    }

    // ---------- validasi password (US-01: minimal 8 karakter) ----------

    @Test
    void passwordTujuhKarakterDitolak() throws Exception {
        daftar("budi@mail.com", "1234567")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors.password").value("Password minimal 8 dan maksimal 64 karakter"));
    }

    @Test
    void passwordDelapanKarakterDiterima() throws Exception {
        daftar("budi@mail.com", "12345678").andExpect(status().isCreated());
    }

    @Test
    void password64KarakterDiterima() throws Exception {
        daftar("budi@mail.com", "a".repeat(64)).andExpect(status().isCreated());
    }

    @Test
    void password65KarakterDitolak() throws Exception {
        daftar("budi@mail.com", "a".repeat(65))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.password").value("Password minimal 8 dan maksimal 64 karakter"));
    }

    @Test
    void passwordKosongDitolak() throws Exception {
        // Kosong melanggar @NotBlank dan @Size sekaligus; pesan "wajib diisi" yang dipilih.
        daftar("budi@mail.com", "")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.password").value("Password wajib diisi"));
    }

    @Test
    void password72ByteDiterima() throws Exception {
        String password = "😀".repeat(18);
        assertThat(password.getBytes(StandardCharsets.UTF_8)).hasSize(72);

        daftar("budi@mail.com", password).andExpect(status().isCreated());
    }

    @Test
    void password73ByteDitolakBukan500() throws Exception {
        // 37 unit UTF-16 (lolos batas 64 karakter) tetapi 73 byte: melewati batas BCrypt.
        String password = "a" + "😀".repeat(18);
        assertThat(password.getBytes(StandardCharsets.UTF_8)).hasSize(73);

        daftar("budi@mail.com", password)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors.password")
                .value("Password terlalu panjang. Kurangi huruf khusus atau emoji."));
    }

    // ---------- bentuk error ----------

    @Test
    void duaKolomSalahSekaligusDilaporkanBersama() throws Exception {
        daftar("bukan-email", "pendek")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.email").value("Format email tidak valid"))
            .andExpect(jsonPath("$.errors.password").value("Password minimal 8 dan maksimal 64 karakter"));
    }

    @Test
    void bodyBukanJsonDitolak() throws Exception {
        daftar("ini bukan json")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"))
            .andExpect(jsonPath("$.title").value("Format permintaan tidak valid"));
    }

    // ---------- password tidak bocor ----------

    @Test
    void passwordTidakMunculDiResponse() throws Exception {
        String sukses = daftar("budi@mail.com", PASSWORD)
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        String ganda = daftar("budi@mail.com", PASSWORD)
            .andExpect(status().isConflict())
            .andReturn().getResponse().getContentAsString();
        String pendek = "rhs-7ch";
        String validasi = daftar("bukan-email", pendek)
            .andExpect(status().isBadRequest())
            .andReturn().getResponse().getContentAsString();

        for (String body : new String[] {sukses, ganda, validasi}) {
            assertThat(body)
                .doesNotContain(PASSWORD)
                .doesNotContain(pendek)
                .doesNotContain("passwordHash")
                .doesNotContain("$2a$");
        }
    }

    @Test
    void toStringRequestMenyembunyikanPassword() {
        // Spring mencetak body request lewat toString() pada log DEBUG.
        assertThat(new RegisterRequest("budi@mail.com", PASSWORD).toString())
            .doesNotContain(PASSWORD)
            .contains("password=***");
    }

    @Test
    void endpointLainTetapTertutup() throws Exception {
        // Hanya POST register yang dibuka; GET ke alamat yang sama tetap butuh login.
        // Sejak JWT (B.1.4) penolakannya 401 (sebelumnya 403).
        mockMvc.perform(get(URL))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }
}
