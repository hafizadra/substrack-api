package com.hafizadra.substrack.api.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Alat bantu test profil (US-17, P.1.2): akun uji, body JSON, dan token dengan iat tertentu. */
final class AkunUji {

    static final JsonMapper JSON = JsonMapper.builder().build();

    /** Id dan token login akun uji. */
    record Akun(long id, String token) {
        String bearer() {
            return "Bearer " + token;
        }
    }

    private AkunUji() {
    }

    /** Daftar lalu masuk lewat HTTP, persis seperti aplikasi. */
    static Akun daftarDanMasuk(MockMvc mockMvc, String email, String password) throws Exception {
        String akun = body("email", email, "password", password);
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(akun))
            .andExpect(status().isCreated());
        String isi = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(akun))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        JsonNode json = JSON.readTree(isi);
        return new Akun(json.get("user").get("id").asLong(), json.get("accessToken").asString());
    }

    /**
     * Body JSON dari pasangan kunci–nilai. Lewat Jackson, jadi baris baru, emoji, dan
     * null ditulis dengan benar.
     */
    static String body(Object... kunciNilai) {
        Map<String, Object> isi = new LinkedHashMap<>();
        for (int i = 0; i < kunciNilai.length; i += 2) {
            isi.put((String) kunciNilai[i], kunciNilai[i + 1]);
        }
        return JSON.writeValueAsString(isi);
    }

    /**
     * Token uji yang ditandatangani kunci server dengan iat tertentu (pola
     * TokenRevocationTest). Dipakai sebagai "token lama": token hasil login bisa terbit di
     * detik yang sama dengan penggantian password dan tetap lolos (batasan K1), jadi
     * test yang memakainya tidak stabil.
     */
    static String tokenDenganIat(JwtEncoder encoder, long userId, Instant iat) {
        JwtClaimsSet klaim = JwtClaimsSet.builder()
            .subject(Long.toString(userId))
            .claim("role", "USER")
            .issuer("substrack-api")
            .issuedAt(iat)
            .expiresAt(iat.plus(Duration.ofDays(7)))
            .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return encoder.encode(JwtEncoderParameters.from(header, klaim)).getTokenValue();
    }
}
