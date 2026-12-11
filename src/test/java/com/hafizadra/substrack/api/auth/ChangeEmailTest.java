package com.hafizadra.substrack.api.auth;

import static com.hafizadra.substrack.api.auth.AkunUji.body;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

/**
 * US-17 PR-3, PR-4, PR-5: PUT /api/v1/auth/me/email (architecture 7.5.2–7.5.4).
 * Setiap test berjalan dalam transaksi yang di-rollback.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ChangeEmailTest {

    private static final String URL = "/api/v1/auth/me/email";
    private static final String EMAIL = "lama@mail.com";
    private static final String EMAIL_BARU = "baru@mail.com";
    private static final String EMAIL_LAIN = "dipakai@mail.com";
    private static final String PASSWORD = "rahasia-uji-6620";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private AkunUji.Akun akun;

    @BeforeEach
    void daftarDanMasuk() throws Exception {
        akun = AkunUji.daftarDanMasuk(mockMvc, EMAIL, PASSWORD);
    }

    private ResultActions ganti(String email, String currentPassword) throws Exception {
        return gantiDengan(akun.bearer(), body("email", email, "currentPassword", currentPassword));
    }

    private ResultActions gantiDengan(String bearer, String isi) throws Exception {
        return mockMvc.perform(put(URL)
            .header(HttpHeaders.AUTHORIZATION, bearer)
            .contentType(MediaType.APPLICATION_JSON)
            .content(isi));
    }

    private ResultActions masuk(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body("email", email, "password", password)));
    }

    private Map<String, Object> baris() {
        entityManager.flush();
        return jdbc.queryForMap("SELECT email, updated_at, password_changed_at FROM users WHERE id = :id",
            Map.of("id", akun.id()));
    }

    private void daftarkanAkunLain() throws Exception {
        AkunUji.daftarDanMasuk(mockMvc, EMAIL_LAIN, "rahasia-lain-9001");
    }

    // ---------- berhasil ----------

    @Test
    void emailBerhasilDigantiDanTampilDiProfil() throws Exception {
        ganti(EMAIL_BARU, PASSWORD)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(akun.id()))
            .andExpect(jsonPath("$.email").value(EMAIL_BARU))
            .andExpect(jsonPath("$.accessToken").doesNotExist());

        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, akun.bearer()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value(EMAIL_BARU));
    }

    /** PR-5: setelah ganti email, hanya email baru yang diterima saat masuk. */
    @Test
    void masukHanyaDenganEmailBaru() throws Exception {
        ganti(EMAIL_BARU, PASSWORD).andExpect(status().isOk());

        masuk(EMAIL_BARU, PASSWORD).andExpect(status().isOk())
            .andExpect(jsonPath("$.user.id").value(akun.id()));
        masuk(EMAIL, PASSWORD).andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    /** Normalisasi sama dengan register (US-01): trim dan huruf kecil. */
    @Test
    void emailBaruDinormalisasi() throws Exception {
        ganti("  Baru@Mail.COM ", PASSWORD).andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value(EMAIL_BARU));
        assertThat(baris().get("email")).isEqualTo(EMAIL_BARU);
    }

    /** PR-4 / R3: email yang sama dengan email sekarang bukan bentrok; tidak ada yang berubah. */
    @Test
    void emailSamaDenganSekarangDiterimaTanpaPerubahan() throws Exception {
        Object updatedAtSebelum = baris().get("updated_at");

        ganti(" LAMA@mail.com ", PASSWORD).andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value(EMAIL));

        Map<String, Object> sesudah = baris();
        assertThat(sesudah.get("email")).isEqualTo(EMAIL);
        assertThat(sesudah.get("updated_at")).isEqualTo(updatedAtSebelum);
    }

    /** P6: ganti email tidak mencabut token; password_changed_at tetap null. */
    @Test
    void gantiEmailTidakMencabutToken() throws Exception {
        String tokenLama = AkunUji.tokenDenganIat(jwtEncoder, akun.id(),
            Instant.now().truncatedTo(ChronoUnit.SECONDS).minus(Duration.ofMinutes(1)));

        ganti(EMAIL_BARU, PASSWORD).andExpect(status().isOk());

        assertThat(baris().get("password_changed_at")).isNull();
        for (String token : new String[] {akun.token(), tokenLama}) {
            mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL_BARU));
            mockMvc.perform(get("/api/v1/subscriptions").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
        }
    }

    // ---------- PR-4: email dipakai akun lain ----------

    @Test
    void emailDipakaiAkunLainDitolak409() throws Exception {
        daftarkanAkunLain();

        ganti(EMAIL_LAIN, PASSWORD)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"))
            .andExpect(jsonPath("$.detail").value("Email sudah digunakan"));
        assertThat(baris().get("email")).isEqualTo(EMAIL);
    }

    @Test
    void emailDipakaiAkunLainBedaHurufDitolak409() throws Exception {
        daftarkanAkunLain();

        ganti(" Dipakai@MAIL.com", PASSWORD)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
    }

    // ---------- PR-3: password saat ini ----------

    @Test
    void passwordSaatIniSalahDitolak400() throws Exception {
        ganti(EMAIL_BARU, "bukan-password-ini")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors.currentPassword").value("Password saat ini salah"))
            .andExpect(jsonPath("$.errors.email").doesNotExist());
        assertThat(baris().get("email")).isEqualTo(EMAIL);
    }

    /**
     * Urutan 7.5.3: password diperiksa sebelum email unik, supaya endpoint ini tidak bisa
     * dipakai menebak email terdaftar tanpa tahu password. 400, bukan 409.
     */
    @Test
    void passwordSalahDanEmailDipakaiDijawab400Bukan409() throws Exception {
        daftarkanAkunLain();

        ganti(EMAIL_LAIN, "bukan-password-ini")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.currentPassword").value("Password saat ini salah"));
    }

    /** Email sama dengan sekarang tetap memerlukan password yang benar. */
    @Test
    void emailSamaTetapiPasswordSalahDitolak400() throws Exception {
        ganti(EMAIL, "bukan-password-ini")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.currentPassword").value("Password saat ini salah"));
    }

    @Test
    void passwordSaatIniKosongDitolak() throws Exception {
        ganti(EMAIL_BARU, "")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.currentPassword").value("Password saat ini wajib diisi"));
        gantiDengan(akun.bearer(), body("email", EMAIL_BARU))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.currentPassword").value("Password saat ini wajib diisi"));
    }

    /** Lebih dari 72 byte tidak mungkin pernah terdaftar: "salah", bukan 500 dari BCrypt. */
    @Test
    void passwordSaatIni73ByteDianggapSalahBukan500() throws Exception {
        ganti(EMAIL_BARU, "a".repeat(73))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.currentPassword").value("Password saat ini salah"));
    }

    // ---------- bentuk email: aturan dan pesan sama dengan register ----------

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "bukan-email | Format email tidak valid",
        "''          | Email wajib diisi",
        "'   '       | Email wajib diisi"
    })
    void emailTidakSahDitolakDenganPesanRegister(String email, String pesan) throws Exception {
        ganti(email, PASSWORD)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors.email").value(pesan));
    }

    @Test
    void emailLebihDari254KarakterDitolak() throws Exception {
        String panjang = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(62) + ".com";
        assertThat(panjang.length()).isGreaterThan(254);

        ganti(panjang, PASSWORD)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.email").value("Email maksimal 254 karakter"));
    }

    @Test
    void duaKolomSalahDilaporkanBersama() throws Exception {
        ganti("bukan-email", "")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.email").value("Format email tidak valid"))
            .andExpect(jsonPath("$.errors.currentPassword").value("Password saat ini wajib diisi"));
    }

    @Test
    void tanpaTokenDitolak401() throws Exception {
        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON)
                .content(body("email", EMAIL_BARU, "currentPassword", PASSWORD)))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    /** US-17 AC3: token yang dicabut tidak bisa mengganti email. */
    @Test
    void tokenDicabutDitolak401() throws Exception {
        Instant sekarang = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        String tokenLama = AkunUji.tokenDenganIat(jwtEncoder, akun.id(), sekarang.minus(Duration.ofMinutes(1)));
        jdbc.update("UPDATE users SET password_changed_at = :waktu WHERE id = :id",
            Map.of("waktu", Timestamp.from(sekarang), "id", akun.id()));
        entityManager.flush();
        entityManager.clear();

        gantiDengan("Bearer " + tokenLama, body("email", EMAIL_BARU, "currentPassword", PASSWORD))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        assertThat(baris().get("email")).isEqualTo(EMAIL);
    }
}
