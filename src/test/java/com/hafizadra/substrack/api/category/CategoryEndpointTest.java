package com.hafizadra.substrack.api.category;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * GET /api/v1/categories (B.1.5): publik tanpa token, berisi 6 kategori seed urut id
 * naik. Kesesuaian tabel dengan seed Drift dijamin SeedDataTest; di sini dibuktikan
 * bahwa API mengirim isi tabel apa adanya.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CategoryEndpointTest {

    private static final String URL = "/api/v1/categories";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final JsonMapper json = JsonMapper.builder().build();

    /** Isi tabel categories dalam bentuk yang sama dengan JSON response. */
    private List<Map<String, Object>> isiTabel() {
        return jdbc.query("SELECT id, name, icon, color FROM categories ORDER BY id", (rs, i) -> {
            Map<String, Object> baris = new LinkedHashMap<>();
            baris.put("id", rs.getLong("id"));
            baris.put("name", rs.getString("name"));
            baris.put("icon", rs.getString("icon"));
            baris.put("color", rs.getString("color"));
            return baris;
        });
    }

    private List<Map<String, Object>> isiResponse(String body) {
        List<Map<String, Object>> hasil = new ArrayList<>();
        for (JsonNode item : json.readTree(body)) {
            Map<String, Object> baris = new LinkedHashMap<>();
            baris.put("id", item.get("id").asLong());
            baris.put("name", item.get("name").asString());
            baris.put("icon", item.get("icon").asString());
            baris.put("color", item.get("color").asString());
            assertThat(item.propertyNames()).containsExactlyInAnyOrder("id", "name", "icon", "color");
            hasil.add(baris);
        }
        return hasil;
    }

    @Test
    void tanpaTokenMengembalikanEnamKategoriSesuaiSeed() throws Exception {
        String body = mockMvc.perform(get(URL))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(6))
            .andExpect(jsonPath("$[0].id").value(1))
            .andExpect(jsonPath("$[0].name").value("Hiburan"))
            .andExpect(jsonPath("$[0].icon").value("movie"))
            .andExpect(jsonPath("$[0].color").value("#E11D48"))
            .andExpect(jsonPath("$[5].id").value(6))
            .andExpect(jsonPath("$[5].name").value("Lainnya"))
            .andReturn().getResponse().getContentAsString();

        assertThat(isiResponse(body)).isEqualTo(isiTabel());
    }

    @Test
    void urutanBerdasarkanIdNaik() throws Exception {
        // Sama dengan LocalCategoryRepository di aplikasi: "Lainnya" (id 6) terakhir.
        String body = mockMvc.perform(get(URL))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();

        assertThat(json.readTree(body).valueStream().map(item -> item.get("id").asLong()))
            .containsExactly(1L, 2L, 3L, 4L, 5L, 6L);
    }

    @Test
    void tokenRusakDiHeaderTidakMembuatGagal() throws Exception {
        mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer salah"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(6));
    }

    @Test
    void tokenSahJugaDiterima() throws Exception {
        String akun = "{\"email\":\"budi@mail.com\",\"password\":\"rahasia-uji-8137\"}";
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(akun))
            .andExpect(status().isCreated());
        String isi = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(akun))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        String token = json.readTree(isi).get("accessToken").asString();

        mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(6));
    }

    @Test
    void postKeCategoriesTetapWajibToken() throws Exception {
        // Hanya GET yang dibuka; metode lain tetap melewati aturan "wajib token".
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }
}
