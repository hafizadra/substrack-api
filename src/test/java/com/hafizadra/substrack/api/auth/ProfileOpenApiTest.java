package com.hafizadra.substrack.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;

/**
 * Swagger P.1.2 (US-17): contoh body ketiga endpoint profil benar-benar diterima server
 * bila dicoba berurutan dengan akun contoh register/login, seperti di Swagger UI. Contoh
 * diambil dari /v3/api-docs (pola OpenApiDocsTest). Semua data di-rollback.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProfileOpenApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void contohProfilDiSwaggerDiterimaServer() throws Exception {
        String isi = mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        JsonNode docs = AkunUji.JSON.readTree(isi);

        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(contoh(docs, "/api/v1/auth/register", "post", "akunDemo")))
            .andExpect(status().isCreated());
        String login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(contoh(docs, "/api/v1/auth/login", "post", "akunDemo")))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        String bearer = "Bearer " + AkunUji.JSON.readTree(login).get("accessToken").asString();

        mockMvc.perform(patch("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(contoh(docs, "/api/v1/auth/me", "patch", "ubahNama")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.displayName").value("Budi Santoso"));
        mockMvc.perform(patch("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(contoh(docs, "/api/v1/auth/me", "patch", "hapusNama")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.displayName").value(org.hamcrest.Matchers.nullValue()));
        mockMvc.perform(put("/api/v1/auth/me/email").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(contoh(docs, "/api/v1/auth/me/email", "put", "gantiEmail")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value("baru@substrack.test"));
        mockMvc.perform(put("/api/v1/auth/me/password").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(contoh(docs, "/api/v1/auth/me/password", "put", "gantiPassword")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    /** Ketiga endpoint profil tampil bergembok (wajib token) di Swagger UI. */
    @Test
    void endpointProfilBergembok() throws Exception {
        JsonNode paths = AkunUji.JSON.readTree(mockMvc.perform(get("/v3/api-docs"))
            .andReturn().getResponse().getContentAsString()).get("paths");

        assertThat(paths.path("/api/v1/auth/me").path("patch").path("security").isEmpty()).isFalse();
        assertThat(paths.path("/api/v1/auth/me/email").path("put").path("security").isEmpty()).isFalse();
        assertThat(paths.path("/api/v1/auth/me/password").path("put").path("security").isEmpty()).isFalse();
    }

    private static String contoh(JsonNode docs, String path, String metode, String nama) {
        JsonNode nilai = docs.path("paths").path(path).path(metode)
            .path("requestBody").path("content").path("application/json")
            .path("examples").path(nama).path("value");
        assertThat(nilai.isMissingNode()).as("contoh %s %s %s", metode, path, nama).isFalse();
        return nilai.isString() ? nilai.asString() : nilai.toString();
    }
}
