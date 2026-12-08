package com.hafizadra.substrack.api.subscription;

import org.springframework.http.HttpStatus;

import com.hafizadra.substrack.api.common.ApiException;

/**
 * Langganan tidak ada, atau ada tetapi milik pengguna lain. Kedua kasus sengaja
 * memakai jawaban yang sama persis (404, bukan 403), supaya klien tidak bisa menebak
 * id mana yang dipakai pengguna lain.
 */
public class SubscriptionNotFoundException extends ApiException {

    public SubscriptionNotFoundException() {
        super(HttpStatus.NOT_FOUND, "SUBSCRIPTION_NOT_FOUND", "Langganan tidak ditemukan.");
    }
}
