package com.hafizadra.substrack.api.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Swagger siap demo (B.1.9): judul, ringkasan di setiap endpoint, dan contoh body
 * yang benar-benar diterima server. Contoh diambil dari /v3/api-docs, bukan dari
 * konstanta Java, jadi yang diuji persis yang tampil di Swagger UI. Semua data
 * di-rollback.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OpenApiDocsTest {

    private static final String JSON_PATH = "application/json";

    @Autowired
    private MockMvc mockMvc;

    private final JsonMapper json = JsonMapper.builder().build();

    private JsonNode docs;

    @BeforeEach
    void muatDokumen() throws Exception {
        String isi = mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        docs = json.readTree(isi);
    }

    @Test
    void judulDanDeskripsiTampil() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
            .andExpect(jsonPath("$.info.title").value("SubsTrack API"))
            .andExpect(jsonPath("$.info.description").isNotEmpty());
    }

    @Test
    void setiapEndpointPunyaRingkasanDanKelompok() {
        List<String> kurang = new ArrayList<>();
        for (Map.Entry<String, JsonNode> path : docs.get("paths").properties()) {
            for (Map.Entry<String, JsonNode> operasi : path.getValue().properties()) {
                JsonNode op = operasi.getValue();
                boolean adaRingkasan = op.hasNonNull("summary") && !op.get("summary").asString().isBlank();
                boolean adaTag = op.has("tags") && !op.get("tags").isEmpty();
                if (!adaRingkasan || !adaTag) {
                    kurang.add(operasi.getKey().toUpperCase() + " " + path.getKey());
                }
            }
        }
        assertThat(kurang).isEmpty();
    }

    @Test
    void contohBodyPadaSwaggerDiterimaServer() throws Exception {
        // US-01: contoh register lalu login dipakai berurutan tanpa diubah.
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(contoh("/api/v1/auth/register", "post", "akunDemo")))
            .andExpect(status().isCreated());
        String login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(contoh("/api/v1/auth/login", "post", "akunDemo")))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        String bearer = "Bearer " + json.readTree(login).get("accessToken").asString();

        // Ketiga contoh POST lolos semua aturan (BR-03, BR-04, BR-06, BR-08).
        long idPertama = -1;
        for (String nama : List.of("bulanan", "trial", "tahunan")) {
            String dibuat = mockMvc.perform(post("/api/v1/subscriptions")
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(contoh("/api/v1/subscriptions", "post", nama)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
            if (idPertama < 0) {
                idPertama = json.readTree(dibuat).get("id").asLong();
            }
        }

        // Contoh PUT (version 0) berlaku untuk langganan yang baru dibuat contoh "bulanan".
        mockMvc.perform(put("/api/v1/subscriptions/" + idPertama)
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(contoh("/api/v1/subscriptions/{id}", "put", "ubahHarga")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.priceIdr").value(65990))
            .andExpect(jsonPath("$.version").value(1));
    }

    /**
     * Isi contoh bernama dari dokumen OpenAPI. springdoc bisa menulisnya sebagai objek
     * JSON atau sebagai teks; keduanya diubah menjadi teks body.
     */
    private String contoh(String path, String metode, String nama) {
        JsonNode nilai = docs.path("paths").path(path).path(metode)
            .path("requestBody").path("content").path(JSON_PATH)
            .path("examples").path(nama).path("value");
        assertThat(nilai.isMissingNode()).as("contoh %s %s %s", metode, path, nama).isFalse();
        return nilai.isString() ? nilai.asString() : nilai.toString();
    }
}
