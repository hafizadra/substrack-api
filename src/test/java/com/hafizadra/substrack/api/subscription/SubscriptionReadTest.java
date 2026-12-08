package com.hafizadra.substrack.api.subscription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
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
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * GET /api/v1/subscriptions dan /{id} (B.1.6): hanya langganan milik pemegang token.
 * Pengguna A tidak pernah melihat data B, baik lewat daftar maupun lewat id; id milik
 * orang lain dijawab 404 yang sama persis dengan id yang tidak ada (bukan 403).
 * Data disiapkan dengan INSERT langsung (SubscriptionRows) karena POST baru ada di B.1.7.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SubscriptionReadTest {

    private static final String URL = "/api/v1/subscriptions";
    private static final String PASSWORD = "rahasia-uji-8137";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private JwtEncoder jwtEncoder;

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

    private long simpan(Map<String, Object> row) {
        return SubscriptionRows.insert(jdbc, row);
    }

    private ResultActions daftar(Akun akun) throws Exception {
        return mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, akun.bearer()));
    }

    private ResultActions satu(Akun akun, Object id) throws Exception {
        return mockMvc.perform(get(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, akun.bearer()));
    }

    private static String body(ResultActions hasil) throws Exception {
        return hasil.andReturn().getResponse().getContentAsString();
    }

    private List<Long> idDalam(String body) {
        return json.readTree(body).valueStream().map(item -> item.get("id").asLong()).toList();
    }

    /** Diubah ke teks lalu dibaca lagi, supaya tipe angka sama dengan hasil parse response. */
    private JsonNode harapan(long id, Map<String, Object> row) {
        return json.readTree(json.writeValueAsString(SubscriptionRows.sebagaiJson(id, row)));
    }

    private static void ditolak401(ResultActions hasil, String instance) throws Exception {
        hasil.andExpect(status().isUnauthorized())
            .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.instance").value(instance))
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
            .andExpect(jsonPath("$.detail").value("Sesi tidak valid atau sudah berakhir. Silakan masuk kembali."));
    }

    private String tokenDenganSub(String sub) {
        Instant sekarang = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .subject(sub)
            .claim("role", "USER")
            .issuer("substrack-api")
            .issuedAt(sekarang)
            .expiresAt(sekarang.plus(Duration.ofDays(7)))
            .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    // ---------- daftar ----------

    @Test
    void daftarKosongUntukPenggunaBaru() throws Exception {
        daftar(a).andExpect(status().isOk())
            .andExpect(content().json("[]"));
    }

    @Test
    void daftarHanyaBerisiMilikPemegangToken() throws Exception {
        long a1 = simpan(SubscriptionRows.active(a.id(), "a-1"));
        long b1 = simpan(SubscriptionRows.active(b.id(), "b-1"));
        long a2 = simpan(SubscriptionRows.trial(a.id(), "a-2"));
        long b2 = simpan(SubscriptionRows.trial(b.id(), "b-2"));
        long b3 = simpan(SubscriptionRows.yearly(b.id(), "b-3"));

        assertThat(idDalam(body(daftar(a).andExpect(status().isOk())))).containsExactlyInAnyOrder(a1, a2);
        assertThat(idDalam(body(daftar(b).andExpect(status().isOk())))).containsExactlyInAnyOrder(b1, b2, b3);
    }

    @Test
    void clientRefSamaMilikDuaPenggunaTetapTerpisah() throws Exception {
        // Keunikan client_ref hanya per pengguna (uk_subscriptions_user_client_ref).
        long milikA = simpan(SubscriptionRows.active(a.id(), "sama"));
        long milikB = simpan(SubscriptionRows.active(b.id(), "sama"));

        assertThat(idDalam(body(daftar(a)))).containsExactly(milikA);
        assertThat(idDalam(body(daftar(b)))).containsExactly(milikB);
    }

    @Test
    void daftarUrutTanggalBayarLaluId() throws Exception {
        // Sama dengan LocalSubscriptionRepository di aplikasi: nextPaymentDate naik, lalu id naik.
        Map<String, Object> jauh = SubscriptionRows.active(a.id(), "jauh");
        jauh.put("next_payment_date", LocalDate.of(2027, 1, 5));
        Map<String, Object> samaPertama = SubscriptionRows.active(a.id(), "sama-1");
        samaPertama.put("next_payment_date", LocalDate.of(2026, 12, 20));
        Map<String, Object> samaKedua = SubscriptionRows.active(a.id(), "sama-2");
        samaKedua.put("next_payment_date", LocalDate.of(2026, 12, 20));
        Map<String, Object> dekat = SubscriptionRows.active(a.id(), "dekat");
        dekat.put("next_payment_date", LocalDate.of(2026, 12, 10));

        long idJauh = simpan(jauh);
        long idSama1 = simpan(samaPertama);
        long idSama2 = simpan(samaKedua);
        long idDekat = simpan(dekat);

        assertThat(idDalam(body(daftar(a)))).containsExactly(idDekat, idSama1, idSama2, idJauh);
    }

    @Test
    void isiDaftarSamaDenganBarisDiTabel() throws Exception {
        Map<String, Object> active = SubscriptionRows.active(a.id(), "a-active");
        Map<String, Object> trial = SubscriptionRows.trial(a.id(), "a-trial");
        Map<String, Object> yearly = SubscriptionRows.yearly(a.id(), "a-yearly");
        long idActive = simpan(active);
        long idTrial = simpan(trial);
        long idYearly = simpan(yearly);

        // Urutan: 2026-12-12 (active), 2026-12-31 (trial), 2027-03-05 (yearly).
        JsonNode hasil = json.readTree(body(daftar(a).andExpect(status().isOk())));
        assertThat(hasil.get(0)).isEqualTo(harapan(idActive, active));
        assertThat(hasil.get(1)).isEqualTo(harapan(idTrial, trial));
        assertThat(hasil.get(2)).isEqualTo(harapan(idYearly, yearly));
    }

    // ---------- satu item ----------

    @Test
    void ambilMilikSendiriMengembalikanSemuaKolom() throws Exception {
        Map<String, Object> row = SubscriptionRows.active(a.id(), "a-1");
        long id = simpan(row);

        JsonNode hasil = json.readTree(body(satu(a, id)
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.userId").doesNotExist())));

        // Perbandingan utuh: semua 20 kunci, termasuk yang bernilai null, tanpa kunci lain.
        assertThat(hasil).isEqualTo(harapan(id, row));
        assertThat(hasil.get("billingMonth").isNull()).isTrue();
        assertThat(hasil.get("trialStartDate").isNull()).isTrue();
        assertThat(hasil.get("billingPeriod").asString()).isEqualTo("MONTHLY");
        assertThat(hasil.get("status").asString()).isEqualTo("ACTIVE");
        assertThat(hasil.get("createdAt").asString()).isEqualTo("2026-12-08T10:00:00Z");
    }

    @Test
    void ambilTrialMengirimKolomTrial() throws Exception {
        // BR-06: TRIAL membawa tanggal trial dan harga setelah trial yang sama dengan harga.
        Map<String, Object> row = SubscriptionRows.trial(a.id(), "a-trial");
        long id = simpan(row);

        satu(a, id).andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("TRIAL"))
            .andExpect(jsonPath("$.trialStartDate").value("2026-12-01"))
            .andExpect(jsonPath("$.trialEndDate").value("2026-12-31"))
            .andExpect(jsonPath("$.priceIdr").value(59_990))
            .andExpect(jsonPath("$.priceAfterTrialIdr").value(59_990));
    }

    @Test
    void ambilYearlyMengirimBillingMonth() throws Exception {
        // BR-03: YEARLY membawa bulan tagihan.
        Map<String, Object> row = SubscriptionRows.yearly(a.id(), "a-yearly");
        long id = simpan(row);

        satu(a, id).andExpect(status().isOk())
            .andExpect(jsonPath("$.billingPeriod").value("YEARLY"))
            .andExpect(jsonPath("$.billingMonth").value(3))
            .andExpect(jsonPath("$.isConverted").value(true))
            .andExpect(jsonPath("$.version").value(4))
            .andExpect(jsonPath("$.updatedAt").value("2026-12-08T11:30:15.123Z"));
    }

    @Test
    void tanggalDikirimPersisTanpaGeser() throws Exception {
        // Zona waktu dikunci UTC: DATE 2026-12-12 harus tetap "2026-12-12" sampai ke JSON.
        long id = simpan(SubscriptionRows.active(a.id(), "a-1"));

        satu(a, id).andExpect(jsonPath("$.nextPaymentDate").value("2026-12-12"))
            .andExpect(jsonPath("$.statusChangedAt").value("2026-12-08"));
    }

    @Test
    void ambilMilikPenggunaLainDijawab404() throws Exception {
        long milikB = simpan(SubscriptionRows.active(b.id(), "b-1"));

        satu(a, milikB).andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("SUBSCRIPTION_NOT_FOUND"))
            .andExpect(jsonPath("$.detail").value("Langganan tidak ditemukan."))
            .andExpect(jsonPath("$.name").doesNotExist());
        // Pemiliknya sendiri tetap bisa membaca.
        satu(b, milikB).andExpect(status().isOk());
    }

    @Test
    void idTidakAdaDijawab404() throws Exception {
        satu(a, 999_999_999L).andExpect(status().isNotFound())
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.code").value("SUBSCRIPTION_NOT_FOUND"))
            .andExpect(jsonPath("$.detail").value("Langganan tidak ditemukan."));
    }

    @Test
    void respons404MilikOrangLainSamaPersisDenganIdTidakAda() throws Exception {
        long milikB = simpan(SubscriptionRows.active(b.id(), "b-1"));

        ObjectNode milikOrangLain = (ObjectNode) json.readTree(body(satu(a, milikB)));
        ObjectNode tidakAda = (ObjectNode) json.readTree(body(satu(a, 999_999_999L)));
        // instance berisi alamat yang diminta, jadi wajar berbeda; sisanya harus identik.
        milikOrangLain.remove("instance");
        tidakAda.remove("instance");

        assertThat(milikOrangLain).isEqualTo(tidakAda);
    }

    @Test
    void idBukanAngkaDijawab400() throws Exception {
        for (String id : List.of("abc", "99999999999999999999")) {
            satu(a, id).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"))
                .andExpect(jsonPath("$.errors.id").value("Format nilai tidak valid."));
        }
    }

    // ---------- token ----------

    @Test
    void daftarTanpaTokenDitolak401() throws Exception {
        ditolak401(mockMvc.perform(get(URL)), URL);
    }

    @Test
    void ambilTanpaTokenDitolak401() throws Exception {
        long id = simpan(SubscriptionRows.active(a.id(), "a-1"));

        ditolak401(mockMvc.perform(get(URL + "/" + id)), URL + "/" + id);
        // Token diperiksa sebelum format id, jadi tanpa token tetap 401, bukan 400.
        ditolak401(mockMvc.perform(get(URL + "/abc")), URL + "/abc");
    }

    @Test
    void tokenPenggunaYangSudahDihapusDitolak401() throws Exception {
        // Keputusan B.1.4/B.1.6: token sah tetapi akunnya sudah tidak ada = sesi tidak valid.
        long id = simpan(SubscriptionRows.active(a.id(), "a-1"));
        jdbc.getJdbcTemplate().update("DELETE FROM users WHERE id = ?", a.id());

        ditolak401(daftar(a), URL);
        ditolak401(satu(a, id), URL + "/" + id);
    }

    @Test
    void tokenDenganSubBukanAngkaDitolak401() throws Exception {
        String token = "Bearer " + tokenDenganSub("bukan-angka");

        ditolak401(mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, token)), URL);
    }
}
