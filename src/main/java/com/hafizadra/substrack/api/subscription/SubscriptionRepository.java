package com.hafizadra.substrack.api.subscription;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {

    /**
     * Semua langganan satu pengguna, urut tanggal bayar lalu id (sama dengan
     * LocalSubscriptionRepository di aplikasi). Dilayani index
     * idx_subscriptions_user_next_payment.
     */
    List<Subscription> findAllByUserIdOrderByNextPaymentDateAscIdAsc(Long userId);

    /**
     * Satu langganan bila id-nya ada <em>dan</em> milik pengguna ini. Satu query untuk
     * keduanya, jadi "tidak ada" dan "milik orang lain" tidak bisa dibedakan.
     */
    Optional<Subscription> findByIdAndUserId(Long id, Long userId);
}
