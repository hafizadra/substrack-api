package com.hafizadra.substrack.api.subscription;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aturan baca langganan (B.1.6). Setiap method menerima id pemilik yang sudah
 * diperiksa CurrentUser, dan setiap query selalu dibatasi id itu.
 */
@Service
public class SubscriptionService {

    private final SubscriptionRepository subscriptions;

    public SubscriptionService(SubscriptionRepository subscriptions) {
        this.subscriptions = subscriptions;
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
}
