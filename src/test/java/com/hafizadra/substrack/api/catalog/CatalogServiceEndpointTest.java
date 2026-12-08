package com.hafizadra.substrack.api.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * GET /api/v1/catalog-services (B.1.5): publik tanpa token, 25 layanan seed urut id
 * naik, dengan filter {@code active} yang bawaannya true (US-03, US-14).
 * Kesesuaian tabel dengan seed Drift dijamin SeedDataTest.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CatalogServiceEndpointTest {

    private static final String URL = "/api/v1/catalog-services";

    /** HBO GO; dinonaktifkan di beberapa test (perubahan di-rollback). */
    private static final long ID_NONAKTIF = 8;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JwtEncoder jwtEncoder;

    private final JsonMapper json = JsonMapper.builder().build();

    private static List<Long> idDari(long awal, long akhir) {
        return LongStream.rangeClosed(awal, akhir).boxed().toList();
    }

    private List<Long> idDalam(String body) {
        return json.readTree(body).valueStream().map(item -> item.get("id").asLong()).toList();
    }

    private void nonaktifkan(long id) {
        assertThat(jdbc.update("UPDATE catalog_services SET is_active = FALSE WHERE id = ?", id)).isEqualTo(1);
    }

    /** Isi tabel catalog_services dalam bentuk yang sama dengan JSON response. */
    private List<Map<String, Object>> isiTabel() {
        return jdbc.query("""
                SELECT id, name, category_id, logo_asset, cancellation_url, is_active
                FROM catalog_services ORDER BY id""", (rs, i) -> {
            Map<String, Object> baris = new LinkedHashMap<>();
            baris.put("id", rs.getLong("id"));
            baris.put("name", rs.getString("name"));
            baris.put("categoryId", rs.getLong("category_id"));
            baris.put("logoAsset", rs.getString("logo_asset"));
            baris.put("cancellationUrl", rs.getString("cancellation_url"));
            baris.put("isActive", rs.getBoolean("is_active"));
            return baris;
        });
    }

    private List<Map<String, Object>> isiResponse(String body) {
        List<Map<String, Object>> hasil = new ArrayList<>();
        for (JsonNode item : json.readTree(body)) {
            // Semua kunci selalu ada, termasuk yang bernilai null.
            assertThat(item.propertyNames()).containsExactlyInAnyOrder(
                "id", "name", "categoryId", "logoAsset", "cancellationUrl", "isActive");
            Map<String, Object> baris = new LinkedHashMap<>();
            baris.put("id", item.get("id").asLong());
            baris.put("name", item.get("name").asString());
            baris.put("categoryId", item.get("categoryId").asLong());
            baris.put("logoAsset", item.get("logoAsset").isNull() ? null : item.get("logoAsset").asString());
            baris.put("cancellationUrl",
                item.get("cancellationUrl").isNull() ? null : item.get("cancellationUrl").asString());
            baris.put("isActive", item.get("isActive").asBoolean());
            hasil.add(baris);
        }
        return hasil;
    }

    // ---------- isi dan urutan ----------

    @Test
    void tanpaParameterMengembalikan25KatalogAktifSesuaiSeed() throws Exception {
        String body = mockMvc.perform(get(URL))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(25))
            .andExpect(jsonPath("$[0].id").value(1))
            .andExpect(jsonPath("$[0].name").value("Netflix"))
            .andExpect(jsonPath("$[0].categoryId").value(1))
            .andExpect(jsonPath("$[0].logoAsset").isEmpty())
            .andExpect(jsonPath("$[0].cancellationUrl").isEmpty())
            .andExpect(jsonPath("$[0].isActive").value(true))
            .andExpect(jsonPath("$[24].id").value(25))
            .andExpect(jsonPath("$[24].name").value("Xbox Game Pass"))
            .andExpect(jsonPath("$[24].categoryId").value(6))
            .andReturn().getResponse().getContentAsString();

        assertThat(isiResponse(body)).isEqualTo(isiTabel());
    }

    @Test
    void urutanBerdasarkanIdNaik() throws Exception {
        // Urutan seed dikelompokkan per kategori (Hiburan 1–8, Musik 9–13, ...).
        String body = mockMvc.perform(get(URL))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();

        assertThat(idDalam(body)).containsExactlyElementsOf(idDari(1, 25));
    }

    // ---------- filter active (US-14: nonaktif, bukan hapus) ----------

    @Test
    void bawaanHanyaYangAktif() throws Exception {
        nonaktifkan(ID_NONAKTIF);

        List<Long> harapan = new ArrayList<>(idDari(1, 25));
        harapan.remove(Long.valueOf(ID_NONAKTIF));
        String body = mockMvc.perform(get(URL))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(24))
            .andReturn().getResponse().getContentAsString();

        assertThat(idDalam(body)).containsExactlyElementsOf(harapan);
        assertThat(json.readTree(body).valueStream().map(item -> item.get("isActive").asBoolean()))
            .containsOnly(true);
    }

    @Test
    void activeTrueSamaDenganBawaan() throws Exception {
        nonaktifkan(ID_NONAKTIF);

        String bawaan = mockMvc.perform(get(URL)).andReturn().getResponse().getContentAsString();
        String activeTrue = mockMvc.perform(get(URL).param("active", "true"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(24))
            .andReturn().getResponse().getContentAsString();

        assertThat(activeTrue).isEqualTo(bawaan);
    }

    @Test
    void activeFalseHanyaYangNonaktif() throws Exception {
        // Seed tidak punya layanan nonaktif: daftar kosong, bukan error.
        mockMvc.perform(get(URL).param("active", "false"))
            .andExpect(status().isOk())
            .andExpect(content().json("[]"));

        nonaktifkan(ID_NONAKTIF);

        mockMvc.perform(get(URL).param("active", "false"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").value(ID_NONAKTIF))
            .andExpect(jsonPath("$[0].name").value("HBO GO"))
            .andExpect(jsonPath("$[0].isActive").value(false));
    }

    @Test
    void activeTidakValidDitolak400() throws Exception {
        mockMvc.perform(get(URL).param("active", "abc"))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.instance").value(URL))
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors.active").value("Nilai harus true atau false."))
            // Nilai yang ditolak tidak dipantulkan ke response.
            .andExpect(content().string(not(containsString("abc"))));
    }

    // ---------- publik ----------

    @Test
    void tokenRusakDiHeaderTidakMembuatGagal() throws Exception {
        mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer salah"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(25));

        // Token bertanda tangan sah tetapi sudah kedaluwarsa juga tidak menghalangi.
        Instant sekarang = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .subject("1")
            .claim("role", "USER")
            .issuer("substrack-api")
            .issuedAt(sekarang.minus(Duration.ofDays(8)))
            .expiresAt(sekarang.minus(Duration.ofDays(1)))
            .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        String kedaluwarsa = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + kedaluwarsa))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(25));
    }

    @Test
    void swaggerTidakMemberiGembok() throws Exception {
        // /auth/me sebagai pembanding: membuktikan pemeriksaan "security" ini bekerja.
        mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.paths['/api/v1/categories'].get").exists())
            .andExpect(jsonPath("$.paths['/api/v1/categories'].get.security").doesNotExist())
            .andExpect(jsonPath("$.paths['/api/v1/catalog-services'].get").exists())
            .andExpect(jsonPath("$.paths['/api/v1/catalog-services'].get.security").doesNotExist())
            .andExpect(jsonPath("$.paths['/api/v1/auth/me'].get.security").exists())
            .andExpect(jsonPath("$.security").doesNotExist());
    }
}
