package com.hafizadra.substrack.api.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

/**
 * GET /api/v1/auth/me (B.1.4): hanya token yang sah, ditandatangani kunci server,
 * belum kedaluwarsa, dan dari penerbit substrack-api yang diterima. Semua penolakan
 * berupa 401 ProblemDetail yang sama.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MeTest {

    private static final String URL = "/api/v1/auth/me";
    private static final String EMAIL = "budi@mail.com";
    private static final String PASSWORD = "rahasia-uji-8137";

    @Autowired
    private MockMvc mockMvc;

    /** Encoder server (kunci dari SUBSTRACK_JWT_SECRET), untuk membuat token uji. */
    @Autowired
    private JwtEncoder jwtEncoder;

    private final JsonMapper json = JsonMapper.builder().build();

    private String userId;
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
        userId = json.readTree(isi).get("user").get("id").asString();
    }

    private ResultActions me(String authorization) throws Exception {
        return mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, authorization));
    }

    private static void ditolak401(ResultActions hasil) throws Exception {
        hasil.andExpect(status().isUnauthorized())
            .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.instance").value(URL))
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
            .andExpect(jsonPath("$.detail").value("Sesi tidak valid atau sudah berakhir. Silakan masuk kembali."));
    }

    private static JwtClaimsSet.Builder klaimSah(String sub) {
        Instant sekarang = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        return JwtClaimsSet.builder()
            .subject(sub)
            .claim("role", "USER")
            .issuer("substrack-api")
            .issuedAt(sekarang)
            .expiresAt(sekarang.plus(Duration.ofDays(7)));
    }

    private static String tandatangani(JwtEncoder encoder, JwtClaimsSet claims) {
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private static String base64Url(String teks) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(teks.getBytes(StandardCharsets.UTF_8));
    }

    // ---------- diterima ----------

    @Test
    void meDenganTokenValidMengembalikanProfil() throws Exception {
        me("Bearer " + accessToken)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(Long.parseLong(userId)))
            .andExpect(jsonPath("$.email").value(EMAIL))
            .andExpect(jsonPath("$.role").value("USER"))
            .andExpect(jsonPath("$.createdAt").isString())
            .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    // ---------- ditolak ----------

    @Test
    void meTanpaTokenDitolak401() throws Exception {
        ditolak401(mockMvc.perform(get(URL)));
    }

    @Test
    void meDenganTokenRusakDitolak401() throws Exception {
        ditolak401(me("Bearer ini-bukan-jwt"));
        // Payload ditukar (sub diganti) tetapi tanda tangan lama dipertahankan.
        String[] bagian = accessToken.split("\\.");
        long iat = Instant.now().getEpochSecond();
        String payloadPalsu = base64Url("{\"sub\":\"1\",\"role\":\"ADMIN\",\"iss\":\"substrack-api\",\"iat\":"
            + iat + ",\"exp\":" + (iat + 3600) + "}");
        ditolak401(me("Bearer " + bagian[0] + "." + payloadPalsu + "." + bagian[2]));
    }

    @Test
    void meDenganTokenKunciLainDitolak401() throws Exception {
        byte[] kunciLain = new byte[32];
        new SecureRandom().nextBytes(kunciLain);
        JwtEncoder encoderLain = NimbusJwtEncoder.withSecretKey(new SecretKeySpec(kunciLain, "HmacSHA256")).build();

        ditolak401(me("Bearer " + tandatangani(encoderLain, klaimSah(userId).build())));
    }

    @Test
    void meDenganTokenKedaluwarsaDitolak401() throws Exception {
        // Kedaluwarsa sehari lalu, jauh melewati toleransi jam 60 detik.
        Instant sekarang = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        JwtClaimsSet claims = klaimSah(userId)
            .issuedAt(sekarang.minus(Duration.ofDays(8)))
            .expiresAt(sekarang.minus(Duration.ofDays(1)))
            .build();

        ditolak401(me("Bearer " + tandatangani(jwtEncoder, claims)));
    }

    @Test
    void meDenganTokenAlgNoneDitolak401() throws Exception {
        // Serangan klasik: header "alg":"none" dan tanpa tanda tangan, klaim lain sah.
        long iat = Instant.now().getEpochSecond();
        String payload = "{\"sub\":\"" + userId + "\",\"role\":\"USER\",\"iss\":\"substrack-api\",\"iat\":"
            + iat + ",\"exp\":" + (iat + 3600) + "}";
        String tokenNone = base64Url("{\"alg\":\"none\",\"typ\":\"JWT\"}") + "." + base64Url(payload) + ".";

        ditolak401(me("Bearer " + tokenNone));
    }

    @Test
    void meDenganIssuerLainDitolak401() throws Exception {
        ditolak401(me("Bearer " + tandatangani(jwtEncoder, klaimSah(userId).issuer("penerbit-lain").build())));
    }

    @Test
    void meUntukPenggunaYangTidakAdaDitolak401() throws Exception {
        // Token sah secara kriptografi, tetapi id-nya tidak ada di tabel users.
        ditolak401(me("Bearer " + tandatangani(jwtEncoder, klaimSah("999999999").build())));
    }
}
