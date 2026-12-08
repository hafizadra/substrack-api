package com.hafizadra.substrack.api.subscription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * DELETE /api/v1/subscriptions/{id} (B.1.8): hapus permanen, 204 tanpa body. Tidak ada,
 * sudah dihapus, dan milik orang lain dijawab 404 yang sama. Semua data di-rollback.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SubscriptionDeleteTest {

    private static final String URL = "/api/v1/subscriptions";
    private static final String PASSWORD = "rahasia-uji-8137";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private final JsonMapper json = JsonMapper.builder().build();

    private Akun a;
    private Akun b;

    private record Akun(long id, String token) {
        String bearer() {
            return "Bearer " + token;
        }
    }

    @BeforeEach
    void siapkanDuaPengguna() throws Exception {
        a = daftarDanMasuk("ani@mail.com");
        b = daftarDanMasuk("budi@mail.com");
    }

    private Akun daftarDanMasuk(String email) throws Exception {
        String akun = "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}";
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(akun))
            .andExpect(status().isCreated());
        String isi = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(akun))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        JsonNode login = json.readTree(isi);
        return new Akun(login.get("user").get("id").asLong(), login.get("accessToken").asString());
    }

    private long simpan(Akun akun, String clientRef) {
        return SubscriptionRows.insert(jdbc, SubscriptionRows.active(akun.id(), clientRef));
    }

    private ResultActions hapus(Akun akun, Object id) throws Exception {
        return mockMvc.perform(delete(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, akun.bearer()));
    }

    /**
     * Jumlah baris dengan id ini di tabel. Di server sungguhan DELETE langsung di-commit;
     * di test semuanya satu transaksi, jadi Hibernate perlu flush dulu supaya query JDBC
     * melihat hasilnya.
     */
    private int ada(long id) {
        entityManager.flush();
        return jdbc.getJdbcTemplate().queryForObject("SELECT COUNT(*) FROM subscriptions WHERE id = ?",
            Integer.class, id);
    }

    private static void tidakDitemukan(ResultActions hasil) throws Exception {
        hasil.andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("SUBSCRIPTION_NOT_FOUND"))
            .andExpect(jsonPath("$.detail").value("Langganan tidak ditemukan."));
    }

    @Test
    void hapusMilikSendiriDijawab204LaluGet404() throws Exception {
        long id = simpan(a, "a-1");
        long lain = simpan(a, "a-2");

        hapus(a, id).andExpect(status().isNoContent())
            .andExpect(content().string(""));

        tidakDitemukan(mockMvc.perform(get(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, a.bearer())));
        assertThat(ada(id)).isZero();
        // Hanya baris itu yang terhapus.
        assertThat(ada(lain)).isEqualTo(1);
    }

    @Test
    void hapusKeduaKaliDijawab404() throws Exception {
        // Hapus permanen tanpa jejak: server tidak bisa membedakan "sudah dihapus" dari
        // "tidak pernah ada" atau "milik orang lain", jadi jawabannya sama dengan GET.
        long id = simpan(a, "a-1");

        hapus(a, id).andExpect(status().isNoContent());
        tidakDitemukan(hapus(a, id));
    }

    @Test
    void hapusMilikPenggunaLainDijawab404DanDataTetapAda() throws Exception {
        long milikB = simpan(b, "b-1");

        tidakDitemukan(hapus(a, milikB));
        assertThat(ada(milikB)).isEqualTo(1);
        mockMvc.perform(get(URL + "/" + milikB).header(HttpHeaders.AUTHORIZATION, b.bearer()))
            .andExpect(status().isOk());
    }

    @Test
    void respons404MilikOrangLainSamaPersisDenganIdTidakAda() throws Exception {
        long milikB = simpan(b, "b-1");

        ObjectNode milikOrangLain = (ObjectNode) json.readTree(
            hapus(a, milikB).andReturn().getResponse().getContentAsString());
        ObjectNode tidakAda = (ObjectNode) json.readTree(
            hapus(a, 999_999_999L).andReturn().getResponse().getContentAsString());
        milikOrangLain.remove("instance");
        tidakAda.remove("instance");

        assertThat(milikOrangLain).isEqualTo(tidakAda);
    }

    @Test
    void ubahSetelahDihapusDijawab404() throws Exception {
        long id = simpan(a, "a-1");
        hapus(a, id).andExpect(status().isNoContent());

        String body = """
            {"name":"Netflix","priceIdr":54990,"billingPeriod":"MONTHLY","billingDay":12,
             "nextPaymentDate":"2026-12-12","status":"ACTIVE","statusChangedAt":"2026-12-08","version":0}
            """;
        tidakDitemukan(mockMvc.perform(put(URL + "/" + id)
            .header(HttpHeaders.AUTHORIZATION, a.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body)));
    }

    @Test
    void idBukanAngkaDijawab400() throws Exception {
        hapus(a, "abc").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.id").value("Format nilai tidak valid."));
    }

    @Test
    void tanpaTokenDitolak401DanDataTetapAda() throws Exception {
        long id = simpan(a, "a-1");

        mockMvc.perform(delete(URL + "/" + id))
            .andExpect(status().isUnauthorized())
            .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        assertThat(ada(id)).isEqualTo(1);
    }

    @Test
    void tokenPenggunaYangSudahDihapusDitolak401() throws Exception {
        // Keputusan B.1.6: akun terhapus = sesi tidak valid, bukan 404.
        jdbc.getJdbcTemplate().update("DELETE FROM users WHERE id = ?", a.id());

        hapus(a, 1).andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }
}
