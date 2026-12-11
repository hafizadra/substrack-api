package com.hafizadra.substrack.api.auth;

import static com.hafizadra.substrack.api.auth.AkunUji.body;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

/**
 * US-17 PR-3, PR-6, PR-7: PUT /api/v1/auth/me/password dan pencabutan token
 * (architecture 7.5.3–7.5.4). Setiap test berjalan dalam transaksi yang di-rollback.
 *
 * <p>"Token lama" dibuat dengan iat satu menit lalu (AkunUji.tokenDenganIat). Token hasil
 * login di awal test bisa terbit di detik yang sama dengan penggantian dan tetap lolos
 * (batasan K1, celah paling lama 1 detik), jadi tidak dipakai untuk membuktikan penolakan.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ChangePasswordTest {

    private static final String URL = "/api/v1/auth/me/password";
    private static final String EMAIL = "ganti@mail.com";
    private static final String PASSWORD = "rahasia-uji-7730";
    private static final String PASSWORD_BARU = "rahasia-baru-7731";
    private static final String PESAN_PANJANG = "Password minimal 8 dan maksimal 64 karakter";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private AkunUji.Akun akun;
    private String tokenLama;

    @BeforeEach
    void daftarDanMasuk() throws Exception {
        akun = AkunUji.daftarDanMasuk(mockMvc, EMAIL, PASSWORD);
        tokenLama = AkunUji.tokenDenganIat(jwtEncoder, akun.id(),
            Instant.now().truncatedTo(ChronoUnit.SECONDS).minus(Duration.ofMinutes(1)));
    }

    private ResultActions ganti(String currentPassword, String newPassword) throws Exception {
        return gantiDengan("Bearer " + tokenLama, currentPassword, newPassword);
    }

    private ResultActions gantiDengan(String bearer, String currentPassword, String newPassword) throws Exception {
        return mockMvc.perform(put(URL)
            .header(HttpHeaders.AUTHORIZATION, bearer)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body("currentPassword", currentPassword, "newPassword", newPassword)));
    }

    private String tokenBaruDari(ResultActions hasil) throws Exception {
        String isi = hasil.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return AkunUji.JSON.readTree(isi).get("accessToken").asString();
    }

    private ResultActions panggil(String url, String token) throws Exception {
        return mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private ResultActions masuk(String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body("email", EMAIL, "password", password)));
    }

    private Map<String, Object> baris() {
        entityManager.flush();
        return jdbc.queryForMap("SELECT password_hash, "
            + "DATE_FORMAT(password_changed_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS changed_at "
            + "FROM users WHERE id = :id", Map.of("id", akun.id()));
    }

    /** Hash, password_changed_at, dan token lama tidak berubah setelah penolakan. */
    private void tidakAdaYangBerubah(String hashSebelum) throws Exception {
        Map<String, Object> sesudah = baris();
        assertThat(sesudah.get("password_hash")).isEqualTo(hashSebelum);
        assertThat(sesudah.get("changed_at")).isNull();
        panggil("/api/v1/auth/me", tokenLama).andExpect(status().isOk());
        masuk(PASSWORD).andExpect(status().isOk());
    }

    // ---------- berhasil ----------

    /** Jawaban berbentuk LoginResponse, sama dengan login (architecture 7.5.2). */
    @Test
    void berhasilMengembalikanTokenBaru() throws Exception {
        ganti(PASSWORD, PASSWORD_BARU)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").isNotEmpty())
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.expiresIn").value(604800))
            .andExpect(jsonPath("$.user.id").value(akun.id()))
            .andExpect(jsonPath("$.user.email").value(EMAIL))
            .andExpect(jsonPath("$.user.passwordChangedAt").doesNotExist());
    }

    /** PR-8 (sisi server): token baru langsung lolos semua endpoint bertoken. */
    @Test
    void tokenBaruDiterima() throws Exception {
        String tokenBaru = tokenBaruDari(ganti(PASSWORD, PASSWORD_BARU));

        panggil("/api/v1/auth/me", tokenBaru).andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value(EMAIL));
        panggil("/api/v1/subscriptions", tokenBaru).andExpect(status().isOk());
    }

    /** PR-7 / US-17 AC3: token yang terbit sebelum penggantian ditolak di semua endpoint bertoken. */
    @Test
    void tokenLamaDitolak401SetelahPasswordDiganti() throws Exception {
        panggil("/api/v1/auth/me", tokenLama).andExpect(status().isOk());

        tokenBaruDari(ganti(PASSWORD, PASSWORD_BARU));

        for (String url : new String[] {"/api/v1/auth/me", "/api/v1/subscriptions"}) {
            panggil(url, tokenLama)
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }
    }

    /** Token yang dicabut juga tidak bisa dipakai untuk mengubah profil apa pun. */
    @Test
    void tokenLamaDitolak401DiEndpointProfil() throws Exception {
        tokenBaruDari(ganti(PASSWORD, PASSWORD_BARU));
        String bearer = "Bearer " + tokenLama;

        mockMvc.perform(patch("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(body("displayName", "Budi")))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/v1/auth/me/email").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("email", "lain@mail.com", "currentPassword", PASSWORD_BARU)))
            .andExpect(status().isUnauthorized());
        gantiDengan(bearer, PASSWORD_BARU, "rahasia-ketiga-7732")
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    /**
     * Architecture 7.5.4 poin 1: iat token baru sama persis dengan password_changed_at,
     * dan kolom itu tersimpan tanpa milidetik.
     */
    @Test
    void iatTokenBaruSamaDenganPasswordChangedAt() throws Exception {
        String tokenBaru = tokenBaruDari(ganti(PASSWORD, PASSWORD_BARU));

        Jwt jwt = jwtDecoder.decode(tokenBaru);
        Instant changedAt = Instant.parse((String) baris().get("changed_at"));
        assertThat(changedAt).isEqualTo(jwt.getIssuedAt());
        assertThat(changedAt).isEqualTo(changedAt.truncatedTo(ChronoUnit.SECONDS));
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofDays(7));
    }

    /** PR-6: setelah berhasil, hanya password baru yang diterima saat masuk. */
    @Test
    void masukHanyaDenganPasswordBaru() throws Exception {
        tokenBaruDari(ganti(PASSWORD, PASSWORD_BARU));

        masuk(PASSWORD).andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        masuk(PASSWORD_BARU).andExpect(status().isOk());
    }

    /** Pencabutan hanya mengenai akun yang mengganti password. */
    @Test
    void tokenAkunLainTetapSah() throws Exception {
        AkunUji.Akun lain = AkunUji.daftarDanMasuk(mockMvc, "lain@mail.com", "rahasia-lain-7733");
        String tokenLamaLain = AkunUji.tokenDenganIat(jwtEncoder, lain.id(),
            Instant.now().truncatedTo(ChronoUnit.SECONDS).minus(Duration.ofMinutes(1)));

        tokenBaruDari(ganti(PASSWORD, PASSWORD_BARU));

        panggil("/api/v1/auth/me", tokenLamaLain).andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value("lain@mail.com"));
    }

    /** Batas aturan register diterima: 8 karakter, 64 karakter, 72 byte (36 × "é"). */
    @ParameterizedTest
    @MethodSource("passwordBaruSah")
    void passwordBaruDiBatasAturanDiterima(String passwordBaru) throws Exception {
        tokenBaruDari(ganti(PASSWORD, passwordBaru));
        masuk(passwordBaru).andExpect(status().isOk());
    }

    static Stream<String> passwordBaruSah() {
        return Stream.of("a".repeat(8), "a".repeat(64), "é".repeat(36));
    }

    // ---------- ditolak ----------

    /** PR-3: password saat ini salah → 400 di kolomnya, tidak ada yang berubah. */
    @Test
    void passwordSaatIniSalahDitolak400() throws Exception {
        String hash = (String) baris().get("password_hash");

        ganti("bukan-password-ini", PASSWORD_BARU)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors.currentPassword").value("Password saat ini salah"))
            .andExpect(jsonPath("$.errors.newPassword").doesNotExist());
        tidakAdaYangBerubah(hash);
    }

    @Test
    void passwordSaatIniKosongDitolak() throws Exception {
        ganti("", PASSWORD_BARU)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.currentPassword").value("Password saat ini wajib diisi"));
    }

    @Test
    void passwordSaatIni73ByteDianggapSalahBukan500() throws Exception {
        ganti("a".repeat(73), PASSWORD_BARU)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.currentPassword").value("Password saat ini salah"));
    }

    /** PR-6: aturan dan pesan sama dengan register (NotBlank → Size 8–64 → MaxUtf8Bytes 72). */
    @ParameterizedTest
    @MethodSource("passwordBaruTidakSah")
    void passwordBaruTidakSahDitolakDenganPesanRegister(String passwordBaru, String pesan) throws Exception {
        String hash = (String) baris().get("password_hash");

        ganti(PASSWORD, passwordBaru)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors.newPassword").value(pesan));
        tidakAdaYangBerubah(hash);
    }

    static Stream<Arguments> passwordBaruTidakSah() {
        return Stream.of(
            Arguments.of("", "Password wajib diisi"),
            Arguments.of("a".repeat(7), PESAN_PANJANG),
            Arguments.of("a".repeat(65), PESAN_PANJANG),
            // 36 × "é" (72 byte) + "a" = 37 karakter, 73 byte.
            Arguments.of("é".repeat(36) + "a", "Password terlalu panjang. Kurangi huruf khusus atau emoji."));
    }

    /** PR-6: password baru sama dengan password lama ditolak; token lain tidak dicabut. */
    @Test
    void passwordBaruSamaDenganLamaDitolak() throws Exception {
        String hash = (String) baris().get("password_hash");

        ganti(PASSWORD, PASSWORD)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors.newPassword").value("Password baru harus berbeda dari password saat ini"));
        tidakAdaYangBerubah(hash);
    }

    /** Urutan 7.5.3: password saat ini diperiksa sebelum aturan "harus berbeda". */
    @Test
    void passwordSalahDanBaruSamaHanyaMelaporkanPasswordSaatIni() throws Exception {
        ganti("bukan-password-ini", "bukan-password-ini")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.currentPassword").value("Password saat ini salah"))
            .andExpect(jsonPath("$.errors.newPassword").doesNotExist());
    }

    @Test
    void duaKolomSalahDilaporkanBersama() throws Exception {
        ganti("", "pendek")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.currentPassword").value("Password saat ini wajib diisi"))
            .andExpect(jsonPath("$.errors.newPassword").value(PESAN_PANJANG));
    }

    @Test
    void tanpaTokenDitolak401() throws Exception {
        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON)
                .content(body("currentPassword", PASSWORD, "newPassword", PASSWORD_BARU)))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        masuk(PASSWORD).andExpect(status().isOk());
    }

    /** Password tidak pernah terpantul di jawaban, baik berhasil maupun gagal. */
    @Test
    void passwordTidakMunculDiResponse() throws Exception {
        String berhasil = ganti(PASSWORD, PASSWORD_BARU).andReturn().getResponse().getContentAsString();
        String gagal = gantiDengan(akun.bearer(), "salah-" + PASSWORD_BARU, "rahasia-ketiga-7734")
            .andReturn().getResponse().getContentAsString();

        assertThat(berhasil).doesNotContain(PASSWORD).doesNotContain(PASSWORD_BARU);
        assertThat(gagal).doesNotContain(PASSWORD_BARU).doesNotContain("rahasia-ketiga-7734");
    }
}
