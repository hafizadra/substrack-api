package com.hafizadra.substrack.api.subscription;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hafizadra.substrack.api.auth.CurrentUser;
import com.hafizadra.substrack.api.config.OpenApiConfig;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;

/**
 * Langganan milik pemegang token. Wajib token (SecurityConfig: anyRequest
 * authenticated); id pengguna tidak pernah diambil dari request, hanya dari token.
 */
@RestController
@RequestMapping("/api/v1/subscriptions")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class SubscriptionController {

    private final CurrentUser currentUser;
    private final SubscriptionService subscriptionService;

    public SubscriptionController(CurrentUser currentUser, SubscriptionService subscriptionService) {
        this.currentUser = currentUser;
        this.subscriptionService = subscriptionService;
    }

    @GetMapping
    public List<SubscriptionResponse> daftar(@AuthenticationPrincipal Jwt jwt) {
        return subscriptionService.daftar(currentUser.id(jwt));
    }

    /** Id yang bukan angka dijawab 400 oleh GlobalExceptionHandler. */
    @GetMapping("/{id}")
    public SubscriptionResponse satu(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return subscriptionService.satu(currentUser.id(jwt), id);
    }
}
