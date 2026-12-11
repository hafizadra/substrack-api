package com.hafizadra.substrack.api.auth;

import static com.hafizadra.substrack.api.auth.AkunUji.body;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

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
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

/**
 * US-17 PR-2: PATCH /api/v1/auth/me mengubah atau menghapus nama tampilan
 * (architecture 7.5.1–7.5.2). Setiap test berjalan dalam transaksi yang di-rollback.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UpdateDisplayNameTest {

    private static final String URL = "/api/v1/auth/me";
    private static final String EMAIL = "nama@mail.com";
    private static final String PASSWORD = "rahasia-uji-4410";
    private static final String PESAN_BARIS_BARU = "Nama tidak boleh berisi baris baru";
    private static final String EMOJI = "😀"; // 😀: 1 code point, 2 unit UTF-16

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private AkunUji.Akun akun;

    @BeforeEach
    void daftarDanMasuk() throws Exception {
        akun = AkunUji.daftarDanMasuk(mockMvc, EMAIL, PASSWORD);
    }

    private ResultActions ubah(String isi) throws Exception {
        return ubah(akun.bearer(), isi);
    }

    private ResultActions ubah(String bearer, String isi) throws Exception {
        return mockMvc.perform(patch(URL)
            .header(HttpHeaders.AUTHORIZATION, bearer)
            .contentType(MediaType.APPLICATION_JSON)
            .content(isi));
    }

    private ResultActions ubahNama(String nama) throws Exception {
        return ubah(body("displayName", nama));
    }

    private String namaDiDatabase() {
        entityManager.flush();
        return jdbc.queryForObject("SELECT display_name FROM users WHERE id = :id",
            Map.of("id", akun.id()), String.class);
    }

    private void ditolak(String nama, String pesan) throws Exception {
        ubahNama(nama)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION"))
            .andExpect(jsonPath("$.errors.displayName").value(pesan));
    }

    // ---------- berhasil ----------

    /** PR-2: nama tersimpan dan ikut di GET /auth/me (sumber kartu akun). */
    @Test
    void namaDiisiTersimpanDanTampilDiProfil() throws Exception {
        ubahNama("Budi Santoso")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(akun.id()))
            .andExpect(jsonPath("$.email").value(EMAIL))
            .andExpect(jsonPath("$.displayName").value("Budi Santoso"))
            .andExpect(jsonPath("$.passwordHash").doesNotExist());

        mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, akun.bearer()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.displayName").value("Budi Santoso"));
    }

    /** Aturan P2: spasi di tepi dibuang sebelum disimpan (CHECK di tabel juga menuntutnya). */
    @Test
    void spasiDiTepiDibuang() throws Exception {
        ubahNama("   Budi Santoso  ").andExpect(status().isOk())
            .andExpect(jsonPath("$.displayName").value("Budi Santoso"));
        assertThat(namaDiDatabase()).isEqualTo("Budi Santoso");
    }

    /** trim() juga membuang baris baru di tepi, sama dengan trim() Dart di HP. */
    @Test
    void barisBaruDiTepiDibuang() throws Exception {
        ubahNama("\nBudi\r\n").andExpect(status().isOk())
            .andExpect(jsonPath("$.displayName").value("Budi"));
    }

    /** PR-2: mengosongkan nama berarti menghapusnya (null), bukan menyimpan teks kosong. */
    @ParameterizedTest
    @ValueSource(strings = {"", "   ", " \t\n "})
    void kosongSetelahTrimMenghapusNama(String kosong) throws Exception {
        ubahNama("Budi").andExpect(status().isOk());

        ubahNama(kosong).andExpect(status().isOk())
            .andExpect(jsonPath("$.displayName").value(org.hamcrest.Matchers.nullValue()));
        assertThat(namaDiDatabase()).isNull();
    }

    @Test
    void nullMenghapusNama() throws Exception {
        ubahNama("Budi").andExpect(status().isOk());

        ubah("{\"displayName\":null}").andExpect(status().isOk())
            .andExpect(jsonPath("$.displayName").value(org.hamcrest.Matchers.nullValue()));
        assertThat(namaDiDatabase()).isNull();
    }

    /** Keputusan P.1.2: kunci displayName yang tidak dikirim sama dengan null (nama dihapus). */
    @Test
    void kunciTidakDikirimMenghapusNama() throws Exception {
        ubahNama("Budi").andExpect(status().isOk());

        ubah("{}").andExpect(status().isOk())
            .andExpect(jsonPath("$.displayName").value(org.hamcrest.Matchers.nullValue()));
        assertThat(namaDiDatabase()).isNull();
    }

    @Test
    void limaPuluhKarakterDiterima() throws Exception {
        String nama = "a".repeat(50);
        ubahNama(nama).andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value(nama));
        assertThat(namaDiDatabase()).isEqualTo(nama);
    }

    /** Nama orang Indonesia bisa berisi apostrof, titik, angka, dan emoji (P2: isi bebas). */
    @ParameterizedTest
    @ValueSource(strings = {"Siti Nur'aini", "Andi O'Neil Jr. 2", "Budi 😀", "Đặng Thị Ánh"})
    void karakterUmumDiterima(String nama) throws Exception {
        ubahNama(nama).andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value(nama));
        assertThat(namaDiDatabase()).isEqualTo(nama);
    }

    /**
     * Batas 50 dihitung dalam unit UTF-16 (String.length Dart). 25 emoji = 50 unit diterima
     * dan tersimpan utuh di VARCHAR(50) utf8mb4 (25 code point).
     */
    @Test
    void duaPuluhLimaEmojiDiterima() throws Exception {
        String nama = EMOJI.repeat(25);
        ubahNama(nama).andExpect(status().isOk());
        assertThat(namaDiDatabase()).isEqualTo(nama);
    }

    /** P2: nama tidak unik; hanya label, identitas tetap email/id. */
    @Test
    void namaSamaDenganPenggunaLainDiterima() throws Exception {
        AkunUji.Akun lain = AkunUji.daftarDanMasuk(mockMvc, "nama-lain@mail.com", PASSWORD);
        ubah(lain.bearer(), body("displayName", "Budi")).andExpect(status().isOk());

        ubahNama("Budi").andExpect(status().isOk());
    }

    /** Mengubah nama tidak menyentuh password_changed_at, jadi token yang ada tetap sah. */
    @Test
    void ubahNamaTidakMencabutToken() throws Exception {
        String tokenLama = AkunUji.tokenDenganIat(jwtEncoder, akun.id(),
            Instant.now().truncatedTo(ChronoUnit.SECONDS).minus(Duration.ofMinutes(1)));

        ubahNama("Budi").andExpect(status().isOk());

        entityManager.flush();
        Timestamp changedAt = jdbc.queryForObject("SELECT password_changed_at FROM users WHERE id = :id",
            Map.of("id", akun.id()), Timestamp.class);
        assertThat(changedAt).isNull();
        mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenLama))
            .andExpect(status().isOk());
    }

    // ---------- ditolak ----------

    /** PR-2: lebih dari 50 karakter ditolak di bawah kolomnya; nama lama tidak berubah. */
    @Test
    void limaPuluhSatuKarakterDitolak() throws Exception {
        ubahNama("Budi").andExpect(status().isOk());

        ditolak("a".repeat(51), "Nama maksimal 50 karakter");
        assertThat(namaDiDatabase()).isEqualTo("Budi");
    }

    /** 26 emoji = 52 unit UTF-16, walaupun hanya 26 code point. */
    @Test
    void duaPuluhEnamEmojiDitolak() throws Exception {
        ditolak(EMOJI.repeat(26), "Nama maksimal 50 karakter");
    }

    /**
     * PR-2: baris baru dan karakter kontrol di tengah nama ditolak (\p{Cc}), juga pemisah
     * baris dan paragraf Unicode U+2028/U+2029 (keputusan P.1.2) dan NEL U+0085.
     */
    @ParameterizedTest
    @ValueSource(strings = {"Budi\nSantoso", "Budi\r\nSantoso", "Budi\tSantoso", "Budi\u0007Santoso",
        "Budi\u0085Santoso", "Budi Santoso", "Budi Santoso"})
    void barisBaruDanKarakterKontrolDitolak(String nama) throws Exception {
        ditolak(nama, PESAN_BARIS_BARU);
        assertThat(namaDiDatabase()).isNull();
    }

    @Test
    void tanpaTokenDitolak401() throws Exception {
        mockMvc.perform(patch(URL).contentType(MediaType.APPLICATION_JSON).content(body("displayName", "Budi")))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    /** US-17 AC3: token yang dicabut setelah ganti password tidak bisa mengubah profil. */
    @Test
    void tokenDicabutDitolak401() throws Exception {
        Instant sekarang = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        String tokenLama = AkunUji.tokenDenganIat(jwtEncoder, akun.id(), sekarang.minus(Duration.ofMinutes(1)));
        jdbc.update("UPDATE users SET password_changed_at = :waktu WHERE id = :id",
            Map.of("waktu", Timestamp.from(sekarang), "id", akun.id()));
        entityManager.flush();
        entityManager.clear();

        ubah("Bearer " + tokenLama, body("displayName", "Budi"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        assertThat(namaDiDatabase()).isNull();
    }
}
