package com.hafizadra.substrack.api.subscription;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.hafizadra.substrack.api.auth.CurrentUser;
import com.hafizadra.substrack.api.config.OpenApiConfig;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;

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

    /**
     * 201 + Location untuk langganan baru. 200 tanpa Location bila clientRef sudah
     * pernah dipakai: body berisi data yang tersimpan, isi request diabaikan.
     */
    @Operation(summary = "Buat langganan",
        description = "Aman diulang dengan clientRef: clientRef yang sudah ada dijawab 200 dengan data "
            + "yang tersimpan (isi body diabaikan, tidak ada yang diubah). Tanpa clientRef, server "
            + "membuat UUID dan setiap permintaan membuat langganan baru.")
    @PostMapping
    public ResponseEntity<SubscriptionResponse> buat(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SubscriptionCreateRequest request) {
        SubscriptionService.HasilBuat hasil = subscriptionService.buat(currentUser.id(jwt), request);
        if (!hasil.baru()) {
            return ResponseEntity.ok(hasil.langganan());
        }
        // Host diambil dari request, jadi alamatnya benar juga saat diakses lewat IP Mac.
        URI lokasi = ServletUriComponentsBuilder.fromCurrentRequestUri()
            .path("/{id}")
            .buildAndExpand(hasil.langganan().id())
            .toUri();
        return ResponseEntity.created(lokasi).body(hasil.langganan());
    }
}
