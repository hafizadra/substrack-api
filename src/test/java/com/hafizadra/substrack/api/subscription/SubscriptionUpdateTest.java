package com.hafizadra.substrack.api.subscription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.lang.annotation.Annotation;
import java.lang.reflect.RecordComponent;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * PUT /api/v1/subscriptions/{id} (B.1.8): body lengkap + version. Version lama dijawab
 * 409 (optimistic lock), aturan BR-03, BR-04, BR-06, BR-08, dan US-12 AC5 sama persis
 * dengan POST, milik orang lain dijawab 404 yang sama dengan id tidak ada, dan kolom
 * milik server (clientRef, createdAt) tidak bisa diubah. Semua data di-rollback.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SubscriptionUpdateTest {

    private static final String URL = "/api/v1/subscriptions";
    private static final String PASSWORD = "rahasia-uji-8137";
    private static final String KONFLIK = "Langganan ini sudah diubah sejak terakhir dimuat. Muat ulang lalu coba lagi.";

    /**
     * Waktu lama untuk baris uji, supaya "updatedAt lebih baru" selalu benar walaupun
     * test dijalankan sebelum SubscriptionRows.WAKTU.
     */
    private static final Timestamp DULU = Timestamp.from(Instant.parse("2026-01-01T00:00:00.000Z"));

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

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

    // ---------- data ----------

    /** Baris ACTIVE milik pengguna ini dengan version tertentu, dibuat lewat INSERT langsung. */
    private long simpan(Akun akun, String clientRef, long version) {
        Map<String, Object> row = SubscriptionRows.active(akun.id(), clientRef);
        row.put("version", version);
        row.put("created_at", DULU);
        row.put("updated_at", DULU);
        return SubscriptionRows.insert(jdbc, row);
    }

    /**
     * Body PUT yang isinya sama persis dengan SubscriptionRows.active, ditambah version.
     * Kunci null tetap dikirim seperti aplikasi akan mengirimnya.
     */
    private static Map<String, Object> body(long version) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "Netflix");
        body.put("priceIdr", 54_990);
        body.put("billingPeriod", "MONTHLY");
        body.put("billingDay", 12);
        body.put("billingMonth", null);
        body.put("nextPaymentDate", "2026-12-12");
        body.put("status", "ACTIVE");
        body.put("statusChangedAt", "2026-12-08");
        body.put("categoryId", 1);
        body.put("catalogServiceId", 1);
        body.put("reminderDaysBefore", 3);
        body.put("trialStartDate", null);
        body.put("trialEndDate", null);
        body.put("priceAfterTrialIdr", null);
        body.put("isConverted", false);
        body.put("version", version);
        return body;
    }

    private static Map<String, Object> dengan(Map<String, Object> body, String kunci, Object nilai) {
        body.put(kunci, nilai);
        return body;
    }

    // ---------- pemanggil ----------

    private ResultActions ubah(Akun akun, Object id, Map<String, Object> body) throws Exception {
        return ubahTeks(akun, id, json.writeValueAsString(body));
    }

    private ResultActions ubahTeks(Akun akun, Object id, String body) throws Exception {
        return mockMvc.perform(put(URL + "/" + id)
            .header(HttpHeaders.AUTHORIZATION, akun.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
    }

    private JsonNode isi(ResultActions hasil) throws Exception {
        return json.readTree(hasil.andReturn().getResponse().getContentAsString());
    }

    private Map<String, Object> baris(long id) {
        return jdbc.getJdbcTemplate().queryForMap("SELECT * FROM subscriptions WHERE id = ?", id);
    }

    private static void konflik(ResultActions hasil) throws Exception {
        hasil.andExpect(status().isConflict())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(409))
            .andExpect(jsonPath("$.code").value("SUBSCRIPTION_CONFLICT"))
            .andExpect(jsonPath("$.detail").value(KONFLIK));
    }

    /** 400 VALIDATION dengan pesan ini untuk kolom ini, dan baris tidak berubah. */
    private void ditolak(Map<String, Object> body, String kolom, String pesan) throws Exception {
        long id = simpan(a, "a-1", 0);
        Map<String, Object> sebelum = baris(id);

        ubah(a, id, body).andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors." + kolom).value(pesan));
        assertThat(baris(id)).isEqualTo(sebelum);
    }

    // ---------- sukses ----------

    @Test
    void putValidMengubahDataDanMenaikkanVersionSatu() throws Exception {
        long id = simpan(a, "a-1", 0);
        Object dibuatSebelum = baris(id).get("created_at");

        JsonNode hasil = isi(ubah(a, id, dengan(dengan(body(0), "priceIdr", 65_990), "name", "Netflix Premium"))
            .andExpect(status().isOk()));

        assertThat(hasil.get("id").asLong()).isEqualTo(id);
        assertThat(hasil.get("name").asString()).isEqualTo("Netflix Premium");
        assertThat(hasil.get("priceIdr").asInt()).isEqualTo(65_990);
        assertThat(hasil.get("version").asLong()).isEqualTo(1);
        assertThat(hasil.get("clientRef").asString()).isEqualTo("a-1");
        assertThat(hasil.get("createdAt").asString()).isEqualTo("2026-01-01T00:00:00Z");
        assertThat(Instant.parse(hasil.get("updatedAt").asString())).isAfter(DULU.toInstant());
        assertThat(hasil.has("userId")).isFalse();

        // Yang tersimpan sama dengan respons PUT dan dengan GET sesudahnya.
        Map<String, Object> tersimpan = baris(id);
        assertThat(tersimpan.get("version")).isEqualTo(1L);
        assertThat(tersimpan.get("price_idr")).isEqualTo(65_990);
        assertThat(tersimpan.get("created_at")).isEqualTo(dibuatSebelum);
        JsonNode dariGet = isi(mockMvc.perform(get(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, a.bearer()))
            .andExpect(status().isOk()));
        assertThat(dariGet).isEqualTo(hasil);
    }

    @Test
    void putTanpaPerubahanTidakMenaikkanVersionAtauUpdatedAt() throws Exception {
        // Keputusan B.1.8: version berarti "data berubah"; body yang sama tidak menaikkannya.
        long id = simpan(a, "a-1", 5);

        JsonNode hasil = isi(ubah(a, id, body(5)).andExpect(status().isOk()));

        assertThat(hasil.get("version").asLong()).isEqualTo(5);
        assertThat(hasil.get("updatedAt").asString()).isEqualTo("2026-01-01T00:00:00Z");
        assertThat(baris(id).get("version")).isEqualTo(5L);
    }

    @Test
    void tanggalDisimpanPersisTanpaGeser() throws Exception {
        long id = simpan(a, "a-1", 0);

        JsonNode hasil = isi(ubah(a, id, dengan(body(0), "nextPaymentDate", "2026-12-31"))
            .andExpect(status().isOk()));

        assertThat(hasil.get("nextPaymentDate").asString()).isEqualTo("2026-12-31");
        // Dibaca sebagai teks oleh MySQL sendiri, tanpa konversi zona waktu di Java.
        assertThat(jdbc.getJdbcTemplate().queryForObject(
            "SELECT CAST(next_payment_date AS CHAR) FROM subscriptions WHERE id = ?", String.class, id))
            .isEqualTo("2026-12-31");
    }

    @Test
    void activeBolehDiubahMenjadiTrial() throws Exception {
        // BR-06: TRIAL lengkap dengan data trial dan harga = harga setelah trial.
        long id = simpan(a, "a-1", 0);
        Map<String, Object> trial = body(0);
        trial.put("status", "TRIAL");
        trial.put("trialStartDate", "2026-12-01");
        trial.put("trialEndDate", "2026-12-31");
        trial.put("priceAfterTrialIdr", 54_990);

        ubah(a, id, trial).andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("TRIAL"))
            .andExpect(jsonPath("$.trialEndDate").value("2026-12-31"));
    }

    @Test
    void yearlyBolehDiubahMenjadiMonthlyDenganBulanNull() throws Exception {
        // BR-03: billingMonth dikosongkan bersamaan dengan pindah dari YEARLY.
        long id = SubscriptionRows.insert(jdbc, SubscriptionRows.yearly(a.id(), "a-tahunan"));

        ubah(a, id, body(4)).andExpect(status().isOk())
            .andExpect(jsonPath("$.billingPeriod").value("MONTHLY"))
            .andExpect(jsonPath("$.billingMonth").isEmpty())
            .andExpect(jsonPath("$.version").value(5));
        assertThat(baris(id).get("billing_month")).isNull();
    }

    @Test
    void kolomOpsionalYangTidakDikirimDisimpanNull() throws Exception {
        // Body lengkap, bukan sebagian: kunci yang hilang = null, bukan "biarkan".
        long id = simpan(a, "a-1", 0);
        Map<String, Object> body = body(0);
        body.remove("reminderDaysBefore");
        body.remove("categoryId");

        ubah(a, id, body).andExpect(status().isOk())
            .andExpect(jsonPath("$.reminderDaysBefore").isEmpty())
            .andExpect(jsonPath("$.categoryId").isEmpty());
    }

    @Test
    void kolomMilikServerDiBodyDiabaikan() throws Exception {
        long id = simpan(a, "a-1", 0);
        Map<String, Object> body = dengan(body(0), "name", "Disney+");
        body.put("id", 123_456);
        body.put("clientRef", "ref-lain");
        body.put("userId", b.id());
        body.put("createdAt", "2020-01-01T00:00:00Z");
        body.put("updatedAt", "2020-01-01T00:00:00Z");

        ubah(a, id, body).andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(id))
            .andExpect(jsonPath("$.name").value("Disney+"))
            .andExpect(jsonPath("$.clientRef").value("a-1"))
            .andExpect(jsonPath("$.createdAt").value("2026-01-01T00:00:00Z"));
        Map<String, Object> tersimpan = baris(id);
        assertThat(tersimpan.get("user_id")).isEqualTo(a.id());
        assertThat(tersimpan.get("client_ref")).isEqualTo("a-1");
    }

    // ---------- version dan bentrok ----------

    @Test
    void duaKlienBerurutanYangKeduaMendapat409() throws Exception {
        // Dua perangkat milik pengguna yang sama memuat version 0. Perangkat 1 menyimpan
        // lebih dulu; perangkat 2 masih memegang version 0.
        long id = simpan(a, "a-1", 0);

        ubah(a, id, dengan(body(0), "priceIdr", 60_000)).andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(1));
        konflik(ubah(a, id, dengan(body(0), "priceIdr", 70_000)));

        Map<String, Object> tersimpan = baris(id);
        assertThat(tersimpan.get("price_idr")).isEqualTo(60_000);
        assertThat(tersimpan.get("version")).isEqualTo(1L);
    }

    @Test
    void duaKlienBerurutanDenganVersionDiAtas127() throws Exception {
        // Version dibandingkan sebagai nilai, bukan objek Long: Java hanya menyimpan ulang
        // objek Long -128..127, jadi != pada Long akan salah mulai version 128.
        long id = simpan(a, "a-1", 200);

        ubah(a, id, dengan(body(200), "priceIdr", 60_000)).andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(201));
        konflik(ubah(a, id, dengan(body(200), "priceIdr", 70_000)));
        // Version terbaru tetap diterima.
        ubah(a, id, dengan(body(201), "priceIdr", 80_000)).andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(202));

        assertThat(baris(id).get("price_idr")).isEqualTo(80_000);
    }

    @Test
    void versionLebihBesarDariYangTersimpanDitolak409() throws Exception {
        long id = simpan(a, "a-1", 3);

        konflik(ubah(a, id, body(4)));
        assertThat(baris(id).get("version")).isEqualTo(3L);
    }

    @Test
    void versionTidakDikirimDitolak400() throws Exception {
        Map<String, Object> body = body(0);
        body.remove("version");
        ditolak(body, "version", SubscriptionRules.VERSI_WAJIB);
    }

    @Test
    void versionNullDitolak400() throws Exception {
        ditolak(dengan(body(0), "version", null), "version", SubscriptionRules.VERSI_WAJIB);
    }

    @Test
    void versionNegatifDitolak400() throws Exception {
        ditolak(body(-1), "version", SubscriptionRules.VERSI_RENTANG);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.5", "\"0\""})
    void versionBukanBilanganBulatDitolak400(String nilai) throws Exception {
        long id = simpan(a, "a-1", 0);
        String teks = json.writeValueAsString(body(0)).replace("\"version\":0", "\"version\":" + nilai);

        ubahTeks(a, id, teks).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors.version").value("Harus berupa bilangan bulat."));
    }

    // ---------- isolasi pemilik ----------

    @Test
    void ubahMilikPenggunaLainDijawab404DanDataTidakBerubah() throws Exception {
        long milikB = simpan(b, "b-1", 0);
        Map<String, Object> sebelum = baris(milikB);

        ubah(a, milikB, dengan(body(0), "name", "Dibajak")).andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("SUBSCRIPTION_NOT_FOUND"))
            .andExpect(jsonPath("$.detail").value("Langganan tidak ditemukan."));
        assertThat(baris(milikB)).isEqualTo(sebelum);
    }

    @Test
    void respons404MilikOrangLainSamaPersisDenganIdTidakAda() throws Exception {
        long milikB = simpan(b, "b-1", 0);

        ObjectNode milikOrangLain = (ObjectNode) isi(ubah(a, milikB, body(0)));
        ObjectNode tidakAda = (ObjectNode) isi(ubah(a, 999_999_999L, body(0)));
        // instance berisi alamat yang diminta, jadi wajar berbeda; sisanya harus identik.
        milikOrangLain.remove("instance");
        tidakAda.remove("instance");

        assertThat(milikOrangLain).isEqualTo(tidakAda);
    }

    @Test
    void versionLamaMilikOrangLainTetap404BukanKonflik() throws Exception {
        // 404 diperiksa sebelum 409, supaya version milik orang lain tidak terungkap.
        long milikB = simpan(b, "b-1", 7);

        ubah(a, milikB, body(0)).andExpect(status().isNotFound());
    }

    @Test
    void idBukanAngkaDijawab400() throws Exception {
        ubah(a, "abc", body(0)).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors.id").value("Format nilai tidak valid."));
    }

    @Test
    void tanpaTokenDitolak401() throws Exception {
        long id = simpan(a, "a-1", 0);

        mockMvc.perform(put(URL + "/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body(0))))
            .andExpect(status().isUnauthorized())
            .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void tokenPenggunaYangSudahDihapusDitolak401() throws Exception {
        // Keputusan B.1.6: lewat CurrentUser, bukan 404.
        long id = simpan(a, "a-1", 0);
        jdbc.getJdbcTemplate().update("DELETE FROM users WHERE id = ?", a.id());

        ubah(a, id, body(0)).andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    // ---------- aturan sama dengan POST ----------

    @ParameterizedTest
    @ValueSource(strings = {"name", "priceIdr", "billingPeriod", "billingDay", "nextPaymentDate", "status",
        "statusChangedAt"})
    void kolomWajibTidakBolehKosong(String kolom) throws Exception {
        Map<String, String> pesan = Map.of(
            "name", SubscriptionRules.NAMA_WAJIB,
            "priceIdr", SubscriptionRules.HARGA_WAJIB,
            "billingPeriod", SubscriptionRules.SIKLUS_WAJIB,
            "billingDay", SubscriptionRules.TANGGAL_TAGIHAN_WAJIB,
            "nextPaymentDate", SubscriptionRules.TAGIHAN_BERIKUTNYA_WAJIB,
            "status", SubscriptionRules.STATUS_WAJIB,
            "statusChangedAt", SubscriptionRules.TANGGAL_STATUS_WAJIB);
        ditolak(dengan(body(0), kolom, null), kolom, pesan.get(kolom));
    }

    @Test
    void namaSpasiDitolakDanNamaDiTrim() throws Exception {
        ditolak(dengan(body(0), "name", "   "), "name", SubscriptionRules.NAMA_WAJIB);
        long id = simpan(a, "a-2", 0);
        ubah(a, id, dengan(body(0), "name", "  Vidio  ")).andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Vidio"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 100_000_001})
    void hargaDiLuarBatasDitolak(int harga) throws Exception {
        // BR-08
        ditolak(dengan(body(0), "priceIdr", harga), "priceIdr", SubscriptionRules.HARGA_RENTANG);
    }

    @Test
    void hargaPecahanDitolak() throws Exception {
        // BR-08: uang integer rupiah.
        long id = simpan(a, "a-1", 0);
        String teks = json.writeValueAsString(body(0)).replace("\"priceIdr\":54990", "\"priceIdr\":54990.5");

        ubahTeks(a, id, teks).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.priceIdr").value("Harus berupa bilangan bulat."));
    }

    @Test
    void tanggalTagihanDiLuarBatasDitolak() throws Exception {
        // BR-03
        ditolak(dengan(body(0), "billingDay", 32), "billingDay", SubscriptionRules.TANGGAL_TAGIHAN_RENTANG);
    }

    @Test
    void yearlyTanpaBulanDitolak() throws Exception {
        // BR-03
        ditolak(dengan(body(0), "billingPeriod", "YEARLY"), "billingMonth",
            SubscriptionRules.BULAN_TAGIHAN_WAJIB_TAHUNAN);
    }

    @Test
    void bulanTagihanUntukMonthlyDitolak() throws Exception {
        // BR-03
        ditolak(dengan(body(0), "billingMonth", 3), "billingMonth", SubscriptionRules.BULAN_TAGIHAN_HANYA_TAHUNAN);
    }

    @Test
    void pengingatDiLuarPilihanDitolak() throws Exception {
        // BR-04
        ditolak(dengan(body(0), "reminderDaysBefore", 2), "reminderDaysBefore", SubscriptionRules.PENGINGAT_PILIHAN);
    }

    @Test
    void pengingatTujuhHariUntukMingguanDitolak() throws Exception {
        // BR-04
        Map<String, Object> body = dengan(dengan(body(0), "billingPeriod", "WEEKLY"), "reminderDaysBefore", 7);
        ditolak(body, "reminderDaysBefore", SubscriptionRules.PENGINGAT_MINGGUAN);
    }

    @Test
    void trialTanpaDataTrialDitolak() throws Exception {
        // BR-06
        long id = simpan(a, "a-1", 0);

        ubah(a, id, dengan(body(0), "status", "TRIAL")).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.trialStartDate").value(SubscriptionRules.TRIAL_MULAI_WAJIB))
            .andExpect(jsonPath("$.errors.trialEndDate").value(SubscriptionRules.TRIAL_BERAKHIR_WAJIB))
            .andExpect(jsonPath("$.errors.priceAfterTrialIdr").value(SubscriptionRules.TRIAL_HARGA_WAJIB));
    }

    @Test
    void trialDenganHargaBerbedaDitolak() throws Exception {
        // BR-06
        Map<String, Object> body = body(0);
        body.put("status", "TRIAL");
        body.put("trialStartDate", "2026-12-01");
        body.put("trialEndDate", "2026-12-31");
        body.put("priceAfterTrialIdr", 59_990);
        ditolak(body, "priceIdr", SubscriptionRules.TRIAL_HARGA_SAMA);
    }

    @Test
    void trialBerakhirSebelumMulaiDitolak() throws Exception {
        // US-12 AC5, juga untuk status selain TRIAL.
        Map<String, Object> body = body(0);
        body.put("trialStartDate", "2026-12-10");
        body.put("trialEndDate", "2026-12-09");
        ditolak(body, "trialEndDate", SubscriptionRules.TRIAL_RENTANG);
    }

    @Test
    void kategoriTidakAdaDitolak() throws Exception {
        ditolak(dengan(body(0), "categoryId", 999_999), "categoryId", SubscriptionRules.KATEGORI_TIDAK_ADA);
    }

    @Test
    void katalogTidakAdaDitolak() throws Exception {
        ditolak(dengan(body(0), "catalogServiceId", 999_999), "catalogServiceId",
            SubscriptionRules.KATALOG_TIDAK_ADA);
    }

    @Test
    void statusHarusHurufBesar() throws Exception {
        ditolak(dengan(body(0), "status", "active"), "status",
            "Nilai harus salah satu dari TRIAL, ACTIVE, PAUSED, CANCELLED, EXPIRED.");
    }

    @Test
    void anotasiValidasiSamaPersisDenganPost() throws Exception {
        // Aturan satu kolom ditulis dua kali (dua record); test ini menangkap bila
        // salah satunya diubah tanpa yang lain.
        List<String> kolomPost = namaKomponen(SubscriptionCreateRequest.class);
        List<String> kolomPut = namaKomponen(SubscriptionUpdateRequest.class);
        // Kolom PUT = kolom POST tanpa clientRef, ditambah version di akhir.
        List<String> harapan = new ArrayList<>(kolomPost);
        harapan.remove("clientRef");
        harapan.add("version");
        assertThat(kolomPut).isEqualTo(harapan);

        for (String kolom : kolomPost) {
            if (kolom.equals("clientRef")) {
                continue;
            }
            assertThat(anotasi(SubscriptionUpdateRequest.class, kolom))
                .as("anotasi kolom %s", kolom)
                .isEqualTo(anotasi(SubscriptionCreateRequest.class, kolom));
        }
    }

    private static List<String> namaKomponen(Class<? extends Record> tipe) {
        return Arrays.stream(tipe.getRecordComponents()).map(RecordComponent::getName).toList();
    }

    private static Set<Annotation> anotasi(Class<?> tipe, String kolom) throws NoSuchFieldException {
        return Set.of(tipe.getDeclaredField(kolom).getAnnotations());
    }
}
