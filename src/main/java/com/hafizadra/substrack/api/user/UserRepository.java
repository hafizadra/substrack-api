package com.hafizadra.substrack.api.user;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    /** Email dibandingkan persis; pemanggil wajib mengirim email yang sudah dinormalisasi. */
    boolean existsByEmail(String email);

    /**
     * Ganti email (US-17, P.1.2): apakah email dipakai akun <em>lain</em>. existsByEmail
     * akan menemukan diri sendiri bila email tidak berubah (risiko R3).
     */
    boolean existsByEmailAndIdNot(String email, Long id);

    /** Dipakai login; email harus sudah dinormalisasi seperti di atas. */
    Optional<User> findByEmail(String email);

    /**
     * Dipakai CurrentUser di setiap request bertoken (P.1.1). Kosong bila pengguna tidak
     * ada. Sengaja memilih kolom, bukan entity: findById bisa mengembalikan entity dari
     * cache persistence context walaupun barisnya sudah dihapus atau diubah lewat SQL
     * di transaksi yang sama, sedangkan query kolom selalu membaca database (sama
     * seperti existsById sebelumnya).
     */
    @Query("select new com.hafizadra.substrack.api.user.StatusPassword(u.passwordChangedAt) "
        + "from User u where u.id = :id")
    Optional<StatusPassword> findStatusPasswordById(@Param("id") long id);
}
