package com.hafizadra.substrack.api.subscription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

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

/**
 * POST /api/v1/subscriptions (B.1.7): semua aturan BR-03, BR-04, BR-06, BR-08, dan
 * US-12 AC5 ditegakkan Service dengan pesan bahasa Indonesia sebelum menyentuh CHECK di
 * tabel, termasuk batas yang masih diterima. Juga clientRef yang aman diulang dan
 * pemilik yang selalu diambil dari token. Semua data di-rollback.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SubscriptionCreateTest {

    private static final String URL = "/api/v1/subscriptions";
    private static final String PASSWORD = "rahasia-uji-8137";
    private static final String HARGA_RENTANG = "Biaya harus antara Rp1 dan Rp100.000.000.";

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

    // ---------- body contoh ----------

    /** ACTIVE bulanan yang valid; kunci null tetap dikirim seperti aplikasi akan mengirimnya. */
    private static Map<String, Object> active() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clientRef", null);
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
        return body;
    }

    /** TRIAL valid (BR-06): ketiga kolom trial terisi, harga = harga setelah trial. */
    private static Map<String, Object> trial() {
        Map<String, Object> body = active();
        body.put("name", "Spotify");
        body.put("priceIdr", 59_990);
        body.put("status", "TRIAL");
        body.put("billingDay", 31);
        body.put("nextPaymentDate", "2026-12-31");
        body.put("trialStartDate", "2026-12-01");
        body.put("trialEndDate", "2026-12-31");
        body.put("priceAfterTrialIdr", 59_990);
        return body;
    }

    /** YEARLY valid (BR-03): bulan tagihan terisi. */
    private static Map<String, Object> yearly() {
        Map<String, Object> body = active();
        body.put("name", "iCloud+");
        body.put("priceIdr", 1_500_000);
        body.put("billingPeriod", "YEARLY");
        body.put("billingDay", 5);
        body.put("billingMonth", 3);
        body.put("nextPaymentDate", "2027-03-05");
        body.put("reminderDaysBefore", 7);
        return body;
    }

    private static Map<String, Object> dengan(Map<String, Object> body, String kunci, Object nilai) {
        body.put(kunci, nilai);
        return body;
    }

    // ---------- pemanggil ----------

    private ResultActions kirim(Akun akun, Map<String, Object> body) throws Exception {
        return kirimTeks(akun, json.writeValueAsString(body));
    }

    private ResultActions kirimTeks(Akun akun, String body) throws Exception {
        return mockMvc.perform(post(URL)
            .header(HttpHeaders.AUTHORIZATION, akun.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
    }

    private JsonNode isi(ResultActions hasil) throws Exception {
        return json.readTree(hasil.andReturn().getResponse().getContentAsString());
    }

    private long dibuat(Akun akun, Map<String, Object> body) throws Exception {
        return isi(kirim(akun, body).andExpect(status().isCreated())).get("id").asLong();
    }

    /** 400 VALIDATION dengan satu pesan untuk kolom ini, dan tidak ada yang tersimpan. */
    private void ditolak(Map<String, Object> body, String kolom, String pesan) throws Exception {
        kirim(a, body).andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors." + kolom).value(pesan));
        assertThat(jumlahMilik(a)).isZero();
    }

    private int jumlahMilik(Akun akun) {
        return jdbc.getJdbcTemplate().queryForObject(
            "SELECT COUNT(*) FROM subscriptions WHERE user_id = ?", Integer.class, akun.id());
    }

    // ---------- sukses ----------

    @Test
    void activeBaruDijawab201DenganLocationDanSamaDenganGet() throws Exception {
        ResultActions hasil = kirim(a, active())
            .andExpect(status().isCreated())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.userId").doesNotExist())
            .andExpect(jsonPath("$.version").value(0))
            .andExpect(jsonPath("$.name").value("Netflix"))
            .andExpect(jsonPath("$.priceIdr").value(54_990))
            .andExpect(jsonPath("$.billingPeriod").value("MONTHLY"))
            .andExpect(jsonPath("$.status").value("ACTIVE"))
            .andExpect(jsonPath("$.isConverted").value(false));
        JsonNode dibuat = isi(hasil);
        long id = dibuat.get("id").asLong();

        hasil.andExpect(header().string(HttpHeaders.LOCATION, "http://localhost" + URL + "/" + id));
        String dariGet = mockMvc.perform(get(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, a.bearer()))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(dariGet)).isEqualTo(dibuat);
    }

    @Test
    void trialValidDiterima() throws Exception {
        // BR-06
        kirim(a, trial()).andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("TRIAL"))
            .andExpect(jsonPath("$.trialStartDate").value("2026-12-01"))
            .andExpect(jsonPath("$.trialEndDate").value("2026-12-31"))
            .andExpect(jsonPath("$.priceAfterTrialIdr").value(59_990));
    }

    @Test
    void yearlyDenganBulanDiterima() throws Exception {
        // BR-03
        kirim(a, yearly()).andExpect(status().isCreated())
            .andExpect(jsonPath("$.billingMonth").value(3))
            .andExpect(jsonPath("$.reminderDaysBefore").value(7));
    }

    @ParameterizedTest
    @ValueSource(strings = {"TRIAL", "ACTIVE", "PAUSED", "CANCELLED", "EXPIRED"})
    void semuaStatusBolehDibuat(String status) throws Exception {
        // B.3 memindahkan data lokal dengan status apa pun.
        kirim(a, dengan(trial(), "status", status)).andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value(status));
    }

    @Test
    void tanggalDisimpanPersisTanpaGeser() throws Exception {
        // Zona waktu dikunci UTC: "2026-12-12" harus kembali "2026-12-12" lewat POST dan GET.
        long id = dibuat(a, active());

        mockMvc.perform(get(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, a.bearer()))
            .andExpect(jsonPath("$.nextPaymentDate").value("2026-12-12"))
            .andExpect(jsonPath("$.statusChangedAt").value("2026-12-08"));
        assertThat(jdbc.getJdbcTemplate().queryForObject(
            "SELECT DATE_FORMAT(next_payment_date, '%Y-%m-%d') FROM subscriptions WHERE id = ?", String.class, id))
            .isEqualTo("2026-12-12");
    }

    @Test
    void namaDiTrimSebelumDisimpan() throws Exception {
        kirim(a, dengan(active(), "name", "  Netflix  ")).andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("Netflix"));
    }

    @Test
    void namaSeratusKarakterDiterimaSeratusSatuDitolak() throws Exception {
        kirim(a, dengan(active(), "name", "N".repeat(100))).andExpect(status().isCreated());
        kirim(a, dengan(active(), "name", "N".repeat(101))).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.name").value("Nama maksimal 100 karakter"));
    }

    @Test
    void namaKosongAtauSpasiDitolak() throws Exception {
        ditolak(dengan(active(), "name", "   "), "name", "Nama wajib diisi");
    }

    @Test
    void waktuDibuatDiisiServerDalamUtc() throws Exception {
        Instant sebelum = Instant.now().minusSeconds(1);
        JsonNode hasil = isi(kirim(a, active()).andExpect(status().isCreated()));
        Instant sesudah = Instant.now().plusSeconds(1);

        Instant createdAt = Instant.parse(hasil.get("createdAt").asString());
        assertThat(hasil.get("createdAt").asString()).endsWith("Z");
        assertThat(createdAt).isBetween(sebelum, sesudah);
        assertThat(hasil.get("updatedAt")).isEqualTo(hasil.get("createdAt"));
    }

    @Test
    void isConvertedTidakDikirimDibacaFalse() throws Exception {
        Map<String, Object> body = active();
        body.remove("isConverted");
        kirim(a, body).andExpect(status().isCreated()).andExpect(jsonPath("$.isConverted").value(false));
    }

    // ---------- kolom wajib ----------

    @ParameterizedTest
    @ValueSource(strings = {"name", "priceIdr", "billingPeriod", "billingDay", "nextPaymentDate", "status",
        "statusChangedAt"})
    void kolomWajibTidakBolehKosong(String kolom) throws Exception {
        Map<String, Object> body = active();
        body.remove(kolom);
        kirim(a, body).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors." + kolom).exists());
        assertThat(jumlahMilik(a)).isZero();
    }

    @Test
    void statusChangedAtWajibDariKlien() throws Exception {
        // BR-09: "hari ini" milik HP (BR-13), jadi server tidak mengisi cadangan.
        ditolak(dengan(active(), "statusChangedAt", null), "statusChangedAt", "Tanggal perubahan status wajib diisi");
    }

    // ---------- BR-08 nominal ----------

    @ParameterizedTest
    @ValueSource(ints = {1, 100_000_000})
    void hargaDiBatasDiterima(int harga) throws Exception {
        // BR-08: 1 dan 100.000.000 termasuk.
        kirim(a, dengan(active(), "priceIdr", harga)).andExpect(status().isCreated())
            .andExpect(jsonPath("$.priceIdr").value(harga));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 100_000_001})
    void hargaDiLuarBatasDitolak(int harga) throws Exception {
        // BR-08
        ditolak(dengan(active(), "priceIdr", harga), "priceIdr", HARGA_RENTANG);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 100_000_000})
    void hargaSetelahTrialDiBatasDiterima(int harga) throws Exception {
        // BR-08 dan BR-06 (harga TRIAL = harga setelah trial)
        Map<String, Object> body = trial();
        body.put("priceIdr", harga);
        body.put("priceAfterTrialIdr", harga);
        kirim(a, body).andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 100_000_001})
    void hargaSetelahTrialDiLuarBatasDitolak(int harga) throws Exception {
        // BR-08
        ditolak(dengan(active(), "priceAfterTrialIdr", harga), "priceAfterTrialIdr",
            "Harga setelah trial harus antara Rp1 dan Rp100.000.000.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"54990.5", "54990.0", "\"54990\"", "\"54.990\"", "99999999999"})
    void hargaBukanBilanganBulatDitolak(String nilai) throws Exception {
        // BR-08: uang selalu integer rupiah di JSON; pecahan tidak boleh terpotong diam-diam,
        // teks tidak diubah diam-diam menjadi angka, dan angka di luar int tidak meluap.
        String body = json.writeValueAsString(active()).replace("\"priceIdr\":54990", "\"priceIdr\":" + nilai);
        kirimTeks(a, body).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors.priceIdr").value("Harus berupa bilangan bulat."));
        assertThat(jumlahMilik(a)).isZero();
    }

    // ---------- BR-03 tanggal dan bulan tagihan ----------

    @ParameterizedTest
    @ValueSource(ints = {1, 31})
    void tanggalTagihanDiBatasDiterima(int hari) throws Exception {
        // BR-03
        kirim(a, dengan(active(), "billingDay", hari)).andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 32})
    void tanggalTagihanDiLuarBatasDitolak(int hari) throws Exception {
        // BR-03
        ditolak(dengan(active(), "billingDay", hari), "billingDay", "Tanggal tagihan harus antara 1 dan 31.");
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 12})
    void bulanTagihanDiBatasDiterima(int bulan) throws Exception {
        // BR-03
        kirim(a, dengan(yearly(), "billingMonth", bulan)).andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 13})
    void bulanTagihanDiLuarBatasDitolak(int bulan) throws Exception {
        // BR-03
        ditolak(dengan(yearly(), "billingMonth", bulan), "billingMonth", "Bulan tagihan harus antara 1 dan 12.");
    }

    @Test
    void yearlyTanpaBulanDitolak() throws Exception {
        // BR-03
        ditolak(dengan(yearly(), "billingMonth", null), "billingMonth",
            "Bulan tagihan wajib diisi untuk siklus tahunan.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"WEEKLY", "MONTHLY", "QUARTERLY"})
    void bulanTagihanUntukSiklusLainDitolak(String siklus) throws Exception {
        // BR-03: ditolak, bukan dikosongkan diam-diam.
        Map<String, Object> body = dengan(active(), "billingPeriod", siklus);
        body.put("billingMonth", 3);
        ditolak(body, "billingMonth", "Bulan tagihan hanya untuk siklus tahunan.");
    }

    // ---------- BR-04 pengingat ----------

    @ParameterizedTest
    @ValueSource(ints = {1, 3, 7})
    void pengingatPilihanDiterima(int hari) throws Exception {
        // BR-04
        kirim(a, dengan(active(), "reminderDaysBefore", hari)).andExpect(status().isCreated());
    }

    @Test
    void pengingatMatiDiterimaTanpaNilaiBawaan() throws Exception {
        // BR-04: null = mati; server tidak mengubahnya menjadi 3.
        kirim(a, dengan(active(), "reminderDaysBefore", null)).andExpect(status().isCreated())
            .andExpect(jsonPath("$.reminderDaysBefore").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2, 5, 14, -1})
    void pengingatDiLuarPilihanDitolak(int hari) throws Exception {
        // BR-04
        ditolak(dengan(active(), "reminderDaysBefore", hari), "reminderDaysBefore",
            "Pengingat hanya boleh 1, 3, atau 7 hari sebelum, atau dimatikan.");
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 3})
    void pengingatMingguanSatuAtauTigaDiterima(int hari) throws Exception {
        // BR-04
        Map<String, Object> body = dengan(active(), "billingPeriod", "WEEKLY");
        body.put("reminderDaysBefore", hari);
        kirim(a, body).andExpect(status().isCreated());
    }

    @Test
    void pengingatTujuhHariUntukMingguanDitolak() throws Exception {
        // BR-04 (adaptasi TC-17)
        Map<String, Object> body = dengan(active(), "billingPeriod", "WEEKLY");
        body.put("reminderDaysBefore", 7);
        ditolak(body, "reminderDaysBefore", "Untuk siklus mingguan, pengingat hanya boleh 1 atau 3 hari sebelum.");
    }

    @Test
    void pengingatTujuhHariUntukBulananDiterima() throws Exception {
        // BR-04: batas 7 hanya untuk WEEKLY.
        kirim(a, dengan(active(), "reminderDaysBefore", 7)).andExpect(status().isCreated());
    }

    // ---------- BR-06 trial ----------

    @Test
    void trialTanpaTanggalMulaiDitolak() throws Exception {
        // BR-06
        ditolak(dengan(trial(), "trialStartDate", null), "trialStartDate",
            "Tanggal mulai trial wajib diisi untuk free trial.");
    }

    @Test
    void trialTanpaTanggalBerakhirDitolak() throws Exception {
        // BR-06
        ditolak(dengan(trial(), "trialEndDate", null), "trialEndDate",
            "Tanggal berakhir trial wajib diisi untuk free trial.");
    }

    @Test
    void trialTanpaHargaSetelahTrialDitolak() throws Exception {
        // BR-06
        ditolak(dengan(trial(), "priceAfterTrialIdr", null), "priceAfterTrialIdr",
            "Harga setelah trial wajib diisi untuk free trial.");
    }

    @Test
    void trialDenganHargaBerbedaDitolak() throws Exception {
        // BR-06: biaya TRIAL = harga setelah trial.
        ditolak(dengan(trial(), "priceIdr", 59_991), "priceIdr",
            "Untuk free trial, biaya harus sama dengan harga setelah trial.");
    }

    @Test
    void activeDenganDataTrialDiterima() throws Exception {
        // BR-06: trial yang sudah dikonversi tetap membawa data trialnya, harga boleh berbeda.
        Map<String, Object> body = dengan(trial(), "status", "ACTIVE");
        body.put("priceIdr", 65_000);
        body.put("isConverted", true);
        kirim(a, body).andExpect(status().isCreated())
            .andExpect(jsonPath("$.isConverted").value(true))
            .andExpect(jsonPath("$.priceAfterTrialIdr").value(59_990));
    }

    // ---------- US-12 AC5 rentang trial ----------

    @Test
    void trialBerakhirSamaDenganMulaiDiterima() throws Exception {
        // US-12 AC5: batas termasuk.
        Map<String, Object> body = trial();
        body.put("trialEndDate", "2026-12-01");
        kirim(a, body).andExpect(status().isCreated());
    }

    @Test
    void trialBerakhirSebelumMulaiDitolak() throws Exception {
        // US-12 AC5 (adaptasi TC-23)
        ditolak(dengan(trial(), "trialEndDate", "2026-11-30"), "trialEndDate",
            "Tanggal berakhir trial tidak boleh sebelum tanggal mulai.");
    }

    @Test
    void rentangTrialJugaDicekUntukStatusLain() throws Exception {
        // Sama dengan chk_subscriptions_trial_range yang berlaku untuk semua status.
        Map<String, Object> body = dengan(trial(), "status", "CANCELLED");
        body.put("trialEndDate", "2026-11-30");
        ditolak(body, "trialEndDate", "Tanggal berakhir trial tidak boleh sebelum tanggal mulai.");
    }

    // ---------- enum dan format ----------

    @ParameterizedTest
    @ValueSource(strings = {"monthly", "Monthly", "DAILY", ""})
    void siklusHarusHurufBesarDanDikenal(String siklus) throws Exception {
        ditolak(dengan(active(), "billingPeriod", siklus), "billingPeriod",
            "Nilai harus salah satu dari WEEKLY, MONTHLY, QUARTERLY, YEARLY.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"active", "Active", "AKTIF"})
    void statusHarusHurufBesarDanDikenal(String status) throws Exception {
        ditolak(dengan(active(), "status", status), "status",
            "Nilai harus salah satu dari TRIAL, ACTIVE, PAUSED, CANCELLED, EXPIRED.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-02-30", "12/12/2026", "2026-12-12T00:00:00Z", "besok"})
    void tanggalHarusFormatYyyyMmDd(String tanggal) throws Exception {
        ditolak(dengan(active(), "nextPaymentDate", tanggal), "nextPaymentDate", "Tanggal harus berformat YYYY-MM-DD.");
    }

    @Test
    void jsonRusakTetapMalformedRequest() throws Exception {
        kirimTeks(a, "{\"name\": ").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    // ---------- kategori dan katalog ----------

    @Test
    void kategoriTidakAdaDitolak() throws Exception {
        ditolak(dengan(active(), "categoryId", 999_999), "categoryId", "Kategori tidak ditemukan.");
    }

    @Test
    void katalogTidakAdaDitolak() throws Exception {
        ditolak(dengan(active(), "catalogServiceId", 999_999), "catalogServiceId", "Layanan katalog tidak ditemukan.");
    }

    @Test
    void tanpaKategoriDanKatalogDiterima() throws Exception {
        Map<String, Object> body = dengan(active(), "categoryId", null);
        body.put("catalogServiceId", null);
        kirim(a, body).andExpect(status().isCreated())
            .andExpect(jsonPath("$.categoryId").isEmpty())
            .andExpect(jsonPath("$.catalogServiceId").isEmpty());
    }

    @Test
    void katalogNonaktifBolehDipakai() throws Exception {
        // US-14 menonaktifkan, bukan menghapus; data lama yang memakainya tetap boleh (B.3).
        jdbc.getJdbcTemplate().update("UPDATE catalog_services SET is_active = FALSE WHERE id = 1");
        kirim(a, active()).andExpect(status().isCreated()).andExpect(jsonPath("$.catalogServiceId").value(1));
    }

    // ---------- clientRef ----------

    @Test
    void tanpaClientRefServerMembuatUuidDanSetiapPostBaru() throws Exception {
        Map<String, Object> body = active();
        body.remove("clientRef");
        JsonNode pertama = isi(kirim(a, body).andExpect(status().isCreated()));
        JsonNode kedua = isi(kirim(a, body).andExpect(status().isCreated()));

        assertThat(UUID.fromString(pertama.get("clientRef").asString())).isNotNull();
        assertThat(pertama.get("clientRef")).isNotEqualTo(kedua.get("clientRef"));
        assertThat(jumlahMilik(a)).isEqualTo(2);
    }

    @Test
    void postUlangDenganClientRefSamaMengembalikanDataLama() throws Exception {
        Map<String, Object> body = dengan(active(), "clientRef", "ref-ulang-1");
        JsonNode pertama = isi(kirim(a, body).andExpect(status().isCreated()));

        JsonNode kedua = isi(kirim(a, body)
            .andExpect(status().isOk())
            .andExpect(header().doesNotExist(HttpHeaders.LOCATION)));

        assertThat(kedua).isEqualTo(pertama);
        assertThat(jumlahMilik(a)).isEqualTo(1);
    }

    @Test
    void clientRefSamaIsiBerbedaMengabaikanBodyBaru() throws Exception {
        // Keputusan B.1.7: 200 dengan data yang tersimpan, tidak ada yang diubah.
        JsonNode pertama = isi(kirim(a, dengan(active(), "clientRef", "ref-ulang-2")).andExpect(status().isCreated()));
        Map<String, Object> berbeda = dengan(yearly(), "clientRef", "ref-ulang-2");

        JsonNode kedua = isi(kirim(a, berbeda).andExpect(status().isOk()));

        assertThat(kedua).isEqualTo(pertama);
        assertThat(kedua.get("name").asString()).isEqualTo("Netflix");
        assertThat(jdbc.getJdbcTemplate().queryForObject(
            "SELECT name FROM subscriptions WHERE user_id = ? AND client_ref = 'ref-ulang-2'", String.class, a.id()))
            .isEqualTo("Netflix");
        assertThat(jumlahMilik(a)).isEqualTo(1);
    }

    @Test
    void postUlangTetapDivalidasi() throws Exception {
        // Semua aturan dicek sebelum clientRef: body salah tetap 400 walaupun clientRef sudah ada.
        kirim(a, dengan(active(), "clientRef", "ref-ulang-3")).andExpect(status().isCreated());
        kirim(a, dengan(dengan(active(), "clientRef", "ref-ulang-3"), "priceIdr", 0))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.priceIdr").value(HARGA_RENTANG));
    }

    @Test
    void clientRefSamaMilikPenggunaLainMembuatBaru() throws Exception {
        // Keunikan clientRef per pengguna; data B tidak pernah dikembalikan ke A.
        long milikB = dibuat(b, dengan(yearly(), "clientRef", "ref-sama"));

        JsonNode milikA = isi(kirim(a, dengan(active(), "clientRef", "ref-sama")).andExpect(status().isCreated()));

        assertThat(milikA.get("id").asLong()).isNotEqualTo(milikB);
        assertThat(milikA.get("name").asString()).isEqualTo("Netflix");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "ref dengan spasi", "ref/garis", "é"})
    void clientRefSalahFormatDitolak(String ref) throws Exception {
        ditolak(dengan(active(), "clientRef", ref), "clientRef",
            "clientRef hanya boleh huruf, angka, '-' dan '_', maksimal 64 karakter.");
    }

    @Test
    void clientRef64KarakterDiterima65Ditolak() throws Exception {
        kirim(a, dengan(active(), "clientRef", "r".repeat(64))).andExpect(status().isCreated());
        kirim(a, dengan(active(), "clientRef", "r".repeat(65))).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.clientRef").exists());
    }

    // ---------- pemilik dan token ----------

    @Test
    void userIdDiBodyDiabaikan() throws Exception {
        Map<String, Object> body = dengan(active(), "userId", b.id());
        body.put("id", 123_456);
        body.put("version", 9);

        long id = dibuat(a, body);

        assertThat(jdbc.getJdbcTemplate().queryForObject(
            "SELECT user_id FROM subscriptions WHERE id = ?", Long.class, id)).isEqualTo(a.id());
        assertThat(id).isNotEqualTo(123_456L);
        assertThat(jumlahMilik(b)).isZero();
    }

    @Test
    void tanpaTokenDitolak401() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(active())))
            .andExpect(status().isUnauthorized())
            .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void tokenPenggunaYangSudahDihapusDitolak401() throws Exception {
        // Keputusan B.1.6: CurrentUser menjawab 401, bukan 500 karena FK user_id.
        jdbc.getJdbcTemplate().update("DELETE FROM users WHERE id = ?", a.id());

        kirim(a, active()).andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void tokenRusakDitolak401() throws Exception {
        mockMvc.perform(post(URL)
                .header(HttpHeaders.AUTHORIZATION, "Bearer bukan.token.sah")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(active())))
            .andExpect(status().isUnauthorized());
    }
}
