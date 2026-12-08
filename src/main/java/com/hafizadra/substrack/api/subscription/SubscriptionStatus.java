package com.hafizadra.substrack.api.subscription;

/** Status langganan; ditulis huruf besar di database dan JSON (CHECK chk_subscriptions_status). */
public enum SubscriptionStatus {
    TRIAL,
    ACTIVE,
    PAUSED,
    CANCELLED,
    EXPIRED
}
