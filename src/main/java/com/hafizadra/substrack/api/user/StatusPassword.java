package com.hafizadra.substrack.api.user;

import java.time.Instant;

/**
 * Hasil query UserRepository#findStatusPasswordById: hanya kolom yang dibutuhkan
 * CurrentUser untuk memeriksa token (P.1.1). {@code passwordChangedAt} null = password
 * belum pernah diganti. Tidak pernah dikirim sebagai JSON.
 */
public record StatusPassword(Instant passwordChangedAt) {
}
