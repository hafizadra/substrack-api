package com.hafizadra.substrack.api.category;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Kategori langganan (US-02 AC5), dipetakan ke tabel {@code categories} dari
 * V1__init.sql. Isinya hanya dari seed V2; di Tahap 2 server tidak mengubahnya
 * (US-15 belum dikerjakan), jadi entity ini {@link Immutable}: Hibernate tidak
 * pernah mengirim UPDATE untuknya. Response memakai {@link CategoryResponse}.
 */
@Entity
@Immutable
@Table(name = "categories")
public class Category {

    // Tanpa @GeneratedValue: entity ini tidak pernah disimpan dari aplikasi.
    @Id
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    /** Nama ikon Material, contoh {@code movie}. */
    @Column(nullable = false, length = 50)
    private String icon;

    // Kolomnya CHAR(7), sedangkan String bawaan Hibernate adalah VARCHAR; tanpa
    // baris ini ddl-auto=validate bisa menolak start.
    /** Warna hex, contoh {@code #E11D48}. */
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 7)
    private String color;

    /** Wajib ada untuk JPA. */
    protected Category() {
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getIcon() {
        return icon;
    }

    public String getColor() {
        return color;
    }
}
