package com.hafizadra.substrack.api.user;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/**
 * Akun pengguna (US-01), dipetakan ke tabel {@code users} dari V1__init.sql.
 * Entity ini tidak pernah dikirim sebagai JSON; response memakai {@link UserResponse}.
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Sudah huruf kecil dan di-trim sebelum sampai ke sini (lihat RegisterRequest). */
    @Column(nullable = false, length = 254)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    // Hibernate memetakan enum STRING di MySQL sebagai kolom ENUM(...), sedangkan
    // skema kita memakai VARCHAR + CHECK. Tanpa baris ini ddl-auto=validate gagal.
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private Role role;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Wajib ada untuk JPA; kode aplikasi memakai {@link #baru}. */
    protected User() {
    }

    private User(String email, String passwordHash, Role role) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    /** Pengguna baru hasil register selalu berperan USER. */
    public static User baru(String email, String passwordHash) {
        return new User(email, passwordHash, Role.USER);
    }

    // Kolom waktu sengaja tanpa DEFAULT di tabel, jadi aplikasi yang mengisinya.
    // Instant selalu UTC. Dipotong ke milidetik karena DATETIME(3) hanya
    // menyimpan 3 digit dan MySQL membulatkan (bukan memotong) sisanya, sehingga
    // nilai di objek bisa berbeda 1 ms dari nilai di database.
    @PrePersist
    void sebelumDisimpanPertamaKali() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void sebelumDiubah() {
        updatedAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
