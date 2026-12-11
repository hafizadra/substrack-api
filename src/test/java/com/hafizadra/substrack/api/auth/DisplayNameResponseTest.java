package com.hafizadra.substrack.api.auth;

import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.json.JsonMapper;

/**
 * US-17, tugas P.1.1: UserResponse membawa displayName di jawaban register, login, dan
 * GET /auth/me. Kuncinya selalu ada (null bila belum diisi). Test yang membaca nama
 * dari database sekaligus membuktikan pemetaan kolom display_name di entity User, hal
 * yang tidak diperiksa ddl-auto=validate (validate tidak protes atas kolom yang tidak
 * dipetakan).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DisplayNameResponseTest {

    private static final String EMAIL = "nama@mail.com";
    private static final String AKUN = "{\"email\":\"" + EMAIL + "\",\"password\":\"rahasia-uji-7710\"}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private final JsonMapper json = JsonMapper.builder().build();

    private ResultActions register;

    @BeforeEach
    void daftar() throws Exception {
        register = mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(AKUN))
            .andExpect(status().isCreated());
    }

    private ResultActions login() throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(AKUN))
            .andExpect(status().isOk());
    }

    private ResultActions me() throws Exception {
        String isi = login().andReturn().getResponse().getContentAsString();
        String token = json.readTree(isi).get("accessToken").asString();
        return mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk());
    }

    private void aturNama(String nama) {
        jdbc.update("UPDATE users SET display_name = :nama WHERE email = :email",
            Map.of("nama", nama, "email", EMAIL));
        // Buang entity lama dari cache Hibernate (lihat TokenRevocationTest).
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void registerMengirimDisplayNameNull() throws Exception {
        register
            .andExpect(jsonPath("$", hasKey("displayName")))
            .andExpect(jsonPath("$.displayName").value(nullValue()));
    }

    @Test
    void loginMengirimDisplayNameNull() throws Exception {
        login()
            .andExpect(jsonPath("$.user", hasKey("displayName")))
            .andExpect(jsonPath("$.user.displayName").value(nullValue()));
    }

    @Test
    void meMengirimDisplayNameNull() throws Exception {
        me()
            .andExpect(jsonPath("$", hasKey("displayName")))
            .andExpect(jsonPath("$.displayName").value(nullValue()));
    }

    @Test
    void namaDariDatabaseTampilDiMeDanLogin() throws Exception {
        aturNama("Hafiz Adra");

        me().andExpect(jsonPath("$.displayName").value("Hafiz Adra"));
        login().andExpect(jsonPath("$.user.displayName").value("Hafiz Adra"));
    }

    @Test
    void waktuGantiPasswordTidakPernahDikirim() throws Exception {
        me().andExpect(jsonPath("$.passwordChangedAt").doesNotExist());
    }
}
