package com.hafizadra.substrack.api.subscription;

import org.springframework.http.HttpStatus;

import com.hafizadra.substrack.api.common.ApiException;

/**
 * PUT dengan {@code version} yang sudah tidak sama dengan yang tersimpan: ada perubahan
 * lain (dari perangkat atau tab lain) sejak klien terakhir memuat data. Klien perlu
 * GET ulang, bukan menimpa perubahan itu.
 */
public class SubscriptionConflictException extends ApiException {

    public SubscriptionConflictException() {
        super(HttpStatus.CONFLICT, "SUBSCRIPTION_CONFLICT",
            "Langganan ini sudah diubah sejak terakhir dimuat. Muat ulang lalu coba lagi.");
    }
}
