package com.hafizadra.substrack.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.json.JsonMapper;

/**
 * US-17 AC3, tugas P.1.1: token yang terbit sebelum password diganti ditolak oleh
 * CurrentUser. Endpoint ganti password baru ada di P.1.2, jadi password_changed_at
 * diisi langsung lewat SQL.
 *
 * <p>Jebakan: test @Transactional dan request MockMvc berbagi satu persistence context.
 * Entity User hasil register masih ada di cache Hibernate, sehingga UPDATE lewat JDBC
 * tidak terlihat oleh findById (dipakai AuthService.profil di /auth/me). CurrentUser
 * sendiri memakai query kolom yang selalu membaca database, tetapi setiap UPDATE tetap
 * diikuti flush() dan clear() supaya test tidak bergantung pada detail itu.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TokenRevocationTest {

    private static final String EMAIL = "cabut@mail.com";
    private static final String PASSWORD = "rahasia-uji-5521";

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

    private final JsonMapper json = JsonMapper.builder().build();

    private long userId;
    private String accessToken;

    @BeforeEach
    void daftarDanMasuk() throws Exception {
        String akun = "{\"email\":\"" + EMAIL + "\",\"password\":\"" + PASSWORD + "\"}";
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(akun))
            .andExpect(status().isCreated());
        String isi = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(akun))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        accessToken = json.readTree(isi).get("accessToken").asString();
        userId = json.readTree(isi).get("user").get("id").asLong();
    }

    private ResultActions panggil(String url, String token) throws Exception {
        return mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private void diterima(String token) throws Exception {
        panggil("/api/v1/auth/me", token).andExpect(status().isOk());
        panggil("/api/v1/subscriptions", token).andExpect(status().isOk());
    }

    private void ditolak401(String token) throws Exception {
        for (String url : new String[] {"/api/v1/auth/me", "/api/v1/subscriptions"}) {
            panggil(url, token)
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }
    }

    private void aturPasswordChangedAt(Instant waktu) {
        jdbc.update("UPDATE users SET password_changed_at = :waktu WHERE id = :id",
            Map.of("waktu", Timestamp.from(waktu), "id", userId));
        entityManager.flush();
        entityManager.clear();
    }

    private JwtClaimsSet.Builder klaimDasar() {
        return JwtClaimsSet.builder()
            .subject(Long.toString(userId))
            .claim("role", "USER")
            .issuer("substrack-api");
    }

    private String tandatangani(JwtClaimsSet klaim) {
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, klaim)).getTokenValue();
    }

    /** Token uji dengan iat tertentu, ditandatangani kunci server (pola MeTest). */
    private String tokenDenganIat(Instant iat) {
        return tandatangani(klaimDasar().issuedAt(iat).expiresAt(iat.plus(Duration.ofDays(7))).build());
    }

    /** Token tanpa klaim iat; exp hanya disertakan bila diminta. */
    private String tokenTanpaIat(boolean denganExp) {
        JwtClaimsSet.Builder klaim = klaimDasar();
        if (denganExp) {
            klaim.expiresAt(detikIni().plus(Duration.ofDays(7)));
        }
        return tandatangani(klaim.build());
    }

    private static Instant detikIni() {
        return Instant.now().truncatedTo(ChronoUnit.SECONDS);
    }

    // ---------- R1: melindungi akun lama (termasuk demo@substrack.com) ----------

    /**
     * US-17, risiko R1: akun yang belum pernah ganti password (password_changed_at NULL,
     * keadaan semua baris lama setelah V3) tetap memakai tokennya.
     */
    @Test
    void tokenTetapSahBilaPasswordChangedAtNull() throws Exception {
        Timestamp tersimpan = jdbc.queryForObject("SELECT password_changed_at FROM users WHERE id = :id",
            Map.of("id", userId), Timestamp.class);
        assertThat(tersimpan).isNull();

        diterima(accessToken);
    }

    // ---------- US-17 AC3: batas detik (architecture 7.5.4) ----------

    @Test
    void tokenTerbitSebelumPasswordDigantiDitolak401() throws Exception {
        Instant diganti = detikIni();
        aturPasswordChangedAt(diganti);

        ditolak401(tokenDenganIat(diganti.minusSeconds(1)));
    }

    @Test
    void tokenLoginSebelumPasswordDigantiDitolak401() throws Exception {
        // Token asli dari login (iat <= sekarang), password diganti sedetik kemudian.
        aturPasswordChangedAt(detikIni().plusSeconds(1));

        ditolak401(accessToken);
    }

    @Test
    void tokenTerbitDiDetikYangSamaDiterima() throws Exception {
        // Token baru dari ganti password (P.1.2) punya iat == password_changed_at.
        Instant diganti = detikIni();
        aturPasswordChangedAt(diganti);

        diterima(tokenDenganIat(diganti));
    }

    @Test
    void tokenTerbitSesudahPasswordDigantiDiterima() throws Exception {
        Instant diganti = detikIni();
        aturPasswordChangedAt(diganti);

        diterima(tokenDenganIat(diganti.plusSeconds(1)));
    }

    /** K1: password_changed_at dibandingkan per detik, karena iat hanya berketelitian detik. */
    @Test
    void passwordChangedAtBermilidetikDibandingkanPerDetik() throws Exception {
        Instant detik = detikIni();
        aturPasswordChangedAt(detik.plusMillis(500));

        diterima(tokenDenganIat(detik));
    }

    /**
     * K2: tanpa iat, token tidak bisa dibuktikan lebih baru dari penggantian password.
     * CurrentUser hanya melihat iat null bila token juga tidak punya exp (lihat test
     * berikutnya), jadi kasus ini memakai token tanpa iat dan tanpa exp.
     */
    @Test
    void tokenTanpaIatDanTanpaExpDitolakBilaPasswordPernahDiganti() throws Exception {
        aturPasswordChangedAt(detikIni().minus(Duration.ofDays(1)));

        ditolak401(tokenTanpaIat(false));
    }

    /**
     * Batasan K2 yang diketahui (AGENTS.md, architecture 7.5.4): bila token tidak punya
     * iat tetapi punya exp, MappedJwtClaimSetConverter Spring Security mengisi
     * iat = exp − 1 detik, sehingga token itu lolos. Token seperti ini hanya bisa dibuat
     * bila kunci JWT bocor, dan pemegang kunci bisa memalsukan iat apa pun juga.
     */
    @Test
    void tokenTanpaIatTetapiDenganExpDiberiIatOlehSpring() throws Exception {
        String token = tokenTanpaIat(true);
        Jwt hasil = jwtDecoder.decode(token);
        assertThat(hasil.getIssuedAt()).isEqualTo(hasil.getExpiresAt().minusSeconds(1));

        aturPasswordChangedAt(detikIni().minus(Duration.ofDays(1)));
        diterima(token);
    }

    @Test
    void tokenTanpaIatDiterimaBilaPasswordBelumPernahDiganti() throws Exception {
        diterima(tokenTanpaIat(false));
    }

    // ---------- GET /auth/me lewat CurrentUser ----------

    /** Sebelum P.1.1, me() memanggil Long.parseLong sendiri sehingga kasus ini menjadi 500. */
    @Test
    void meDenganSubBukanAngkaDitolak401() throws Exception {
        Instant sekarang = detikIni();
        JwtClaimsSet klaim = JwtClaimsSet.builder()
            .subject("bukan-angka")
            .claim("role", "USER")
            .issuer("substrack-api")
            .issuedAt(sekarang)
            .expiresAt(sekarang.plus(Duration.ofDays(7)))
            .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, klaim)).getTokenValue();

        panggil("/api/v1/auth/me", token)
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }
}
