package com.hafizadra.substrack.api.subscription;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hafizadra.substrack.api.catalog.CatalogServiceRepository;
import com.hafizadra.substrack.api.category.CategoryRepository;
import com.hafizadra.substrack.api.common.FieldValidationException;
import com.hafizadra.substrack.api.common.UnauthorizedException;

/**
 * Aturan langganan (B.1.6 baca, B.1.7 buat, B.1.8 ubah dan hapus). Setiap method menerima id pemilik yang
 * sudah diperiksa CurrentUser, dan setiap query selalu dibatasi id itu.
 */
@Service
public class SubscriptionService {

    private static final Logger log = LoggerFactory.getLogger(SubscriptionService.class);

    private final SubscriptionRepository subscriptions;
    private final CategoryRepository categories;
    private final CatalogServiceRepository catalogServices;

    public SubscriptionService(SubscriptionRepository subscriptions, CategoryRepository categories,
            CatalogServiceRepository catalogServices) {
        this.subscriptions = subscriptions;
        this.categories = categories;
        this.catalogServices = catalogServices;
    }

    /**
     * Hasil POST. {@code baru} = false berarti clientRef sudah pernah dipakai pengguna ini
     * dan {@code langganan} adalah data yang sudah tersimpan (controller menjawab 200).
     */
    public record HasilBuat(SubscriptionResponse langganan, boolean baru) {
    }

    /** Semua langganan milik pengguna, urut tanggal bayar terdekat lalu id. */
    @Transactional(readOnly = true)
    public List<SubscriptionResponse> daftar(long userId) {
        return subscriptions.findAllByUserIdOrderByNextPaymentDateAscIdAsc(userId).stream()
            .map(SubscriptionResponse::from)
            .toList();
    }

    /** Satu langganan; 404 bila tidak ada atau milik pengguna lain (bukan 403). */
    @Transactional(readOnly = true)
    public SubscriptionResponse satu(long userId, long id) {
        return subscriptions.findByIdAndUserId(id, userId)
            .map(SubscriptionResponse::from)
            .orElseThrow(SubscriptionNotFoundException::new);
    }

    /**
     * Membuat langganan (B.1.7). Urutan: semua aturan dicek dulu, lalu clientRef.
     *
     * <p><b>clientRef aman diulang.</b> Bila klien mengirim clientRef yang sudah pernah
     * dipakai pengguna ini, tidak ada yang disimpan atau diubah; yang dikembalikan adalah
     * data yang tersimpan saat ini, <em>walaupun isi body berbeda</em>. Ini disengaja untuk
     * sinkronisasi B.3: bila respons POST pertama hilang lalu pengguna mengubah datanya
     * secara offline, POST berikutnya memberi aplikasi {@code id} dan {@code version},
     * dan perubahannya dikirim lewat PUT. Bila clientRef tidak dikirim, server membuat
     * UUID, sehingga setiap POST seperti itu membuat langganan baru.
     *
     * <p>Method ini sengaja tanpa {@code @Transactional}: setiap panggilan repository
     * berjalan di transaksinya sendiri. Dengan begitu, INSERT yang gagal karena POST
     * kembar bersamaan tidak merusak query pembacaan ulang sesudahnya.
     */
    public HasilBuat buat(long userId, SubscriptionCreateRequest request) {
        validasi(request);

        if (request.clientRef() != null) {
            Optional<Subscription> lama = subscriptions.findByUserIdAndClientRef(userId, request.clientRef());
            if (lama.isPresent()) {
                return new HasilBuat(SubscriptionResponse.from(lama.get()), false);
            }
        }
        String clientRef = request.clientRef() != null ? request.clientRef() : UUID.randomUUID().toString();
        return simpan(userId, clientRef, request);
    }

    /**
     * Mengganti isi langganan (B.1.8). Urutan: validasi (400, sama persis dengan POST),
     * kepemilikan (404), lalu version (409). 404 sebelum 409 supaya version milik orang
     * lain tidak pernah terungkap.
     */
    @Transactional
    public SubscriptionResponse ubah(long userId, long id, SubscriptionUpdateRequest request) {
        validasi(request);
        Subscription langganan = subscriptions.findByIdAndUserId(id, userId)
            .orElseThrow(SubscriptionNotFoundException::new);
        return terapkan(langganan, request.version(), request);
    }

    /**
     * Cek version, ubah, lalu flush, untuk entity yang sedang dikelola transaksi.
     * Terpisah (package-private) supaya jalur "PUT lain menang tepat sebelum UPDATE"
     * bisa dites langsung, sama seperti {@link #simpan}.
     *
     * <p><b>Dua lapis optimistic lock.</b> {@code @Version} di Hibernate hanya
     * membandingkan dengan version entity yang <em>dimuat dari database</em>, bukan version
     * kiriman klien; tanpa lapis 1, PUT dengan version lama tetap berhasil. Lapis 1
     * membandingkan version klien dengan version tersimpan. Lapis 2 ({@code @Version},
     * {@code UPDATE ... WHERE version = ?}) menangkap PUT lain yang menang di antara
     * SELECT dan UPDATE; keduanya dijawab 409 yang sama.
     */
    SubscriptionResponse terapkan(Subscription langganan, long versiKlien, DataLangganan isi) {
        // Dibandingkan sebagai long primitif: != pada dua objek Long membandingkan
        // alamat objek, dan Java hanya menyimpan ulang objek Long untuk -128..127, jadi
        // version 200 akan selalu dianggap berbeda.
        long versiTersimpan = langganan.getVersion();
        if (versiKlien != versiTersimpan) {
            throw new SubscriptionConflictException();
        }
        langganan.ubah(isi);
        try {
            // Flush di sini, bukan saat commit, supaya penolakan database terjadi di dalam
            // try dan bisa diterjemahkan. Hibernate menaikkan version dan @PreUpdate mengisi
            // updatedAt pada entity yang sama, jadi respons sudah berisi nilai barunya.
            subscriptions.flush();
        } catch (ObjectOptimisticLockingFailureException e) {
            // UPDATE ... WHERE version = ? tidak mengenai baris: version sudah dinaikkan
            // PUT lain, atau barisnya baru saja dihapus.
            throw new SubscriptionConflictException();
        } catch (DataIntegrityViolationException e) {
            throw terjemahkan(e);
        }
        return SubscriptionResponse.from(langganan);
    }

    /**
     * Hapus permanen (B.1.8). Tidak ada dan milik orang lain → 404 yang sama; karena itu
     * DELETE kedua kali juga 404 (tidak ada jejak bahwa data itu pernah ada).
     */
    @Transactional
    public void hapus(long userId, long id) {
        Subscription langganan = subscriptions.findByIdAndUserId(id, userId)
            .orElseThrow(SubscriptionNotFoundException::new);
        subscriptions.delete(langganan);
    }

    /**
     * Aturan antarkolom dan keberadaan kategori/katalog, sama untuk POST dan PUT. Aturan
     * satu kolom sudah dicek {@code @Valid} sebelum method Service dipanggil.
     */
    private void validasi(DataLangganan request) {
        Map<String, String> errors = SubscriptionRules.periksa(request);
        if (request.categoryId() != null && !categories.existsById(request.categoryId())) {
            errors.putIfAbsent("categoryId", SubscriptionRules.KATEGORI_TIDAK_ADA);
        }
        // Katalog nonaktif (US-14) tetap boleh: menyaring yang aktif adalah tugas pemilih
        // layanan di aplikasi (US-03), dan data lama yang memakainya harus tetap bisa
        // dipindahkan ke server (B.3).
        if (request.catalogServiceId() != null && !catalogServices.existsById(request.catalogServiceId())) {
            errors.putIfAbsent("catalogServiceId", SubscriptionRules.KATALOG_TIDAK_ADA);
        }
        if (!errors.isEmpty()) {
            throw new FieldValidationException(errors);
        }
    }

    /**
     * INSERT, dan penerjemahan bila tabel menolaknya. Terpisah (package-private) supaya
     * jalur "dua POST bersamaan" bisa dites langsung tanpa harus membuat race sungguhan.
     */
    HasilBuat simpan(long userId, String clientRef, SubscriptionCreateRequest request) {
        try {
            Subscription baru = subscriptions.saveAndFlush(Subscription.baru(userId, clientRef, request));
            return new HasilBuat(SubscriptionResponse.from(baru), true);
        } catch (DataIntegrityViolationException e) {
            if (SubscriptionConstraints.menyebut(e, SubscriptionConstraints.UNIK_CLIENT_REF)) {
                // Dua POST dengan clientRef sama lolos pencarian bersamaan; yang kalah
                // mengembalikan data pemenangnya, sama seperti POST ulang biasa.
                Subscription pemenang = subscriptions.findByUserIdAndClientRef(userId, clientRef)
                    .orElseThrow(() -> e);
                return new HasilBuat(SubscriptionResponse.from(pemenang), false);
            }
            throw terjemahkan(e);
        }
    }

    /**
     * Pelanggaran yang dikenali diubah menjadi jawaban yang jelas; yang tidak dikenali
     * dikembalikan apa adanya (GlobalExceptionHandler menjawab 500 dengan pesan umum).
     */
    private static RuntimeException terjemahkan(DataIntegrityViolationException e) {
        if (SubscriptionConstraints.menyebut(e, SubscriptionConstraints.FK_PENGGUNA)) {
            // Akun terhapus di antara pemeriksaan CurrentUser dan INSERT.
            return new UnauthorizedException();
        }
        return SubscriptionConstraints.kenali(e)
            .<RuntimeException>map(entry -> {
                // Seharusnya tidak terjadi: berarti ada aturan yang lolos validasi Service.
                log.warn("Constraint {} menolak langganan yang lolos validasi Service", entry.getKey());
                return new FieldValidationException(Map.of(entry.getValue().kolom(), entry.getValue().pesan()));
            })
            .orElse(e);
    }
}
