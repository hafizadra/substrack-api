package com.hafizadra.substrack.api.subscription;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.hafizadra.substrack.api.auth.CurrentUser;
import com.hafizadra.substrack.api.config.OpenApiConfig;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Langganan milik pemegang token. Wajib token (SecurityConfig: anyRequest
 * authenticated); id pengguna tidak pernah diambil dari request, hanya dari token.
 */
@RestController
@RequestMapping("/api/v1/subscriptions")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@Tag(name = "Langganan", description = "Langganan milik pemegang token (wajib Authorize)")
public class SubscriptionController {

    private final CurrentUser currentUser;
    private final SubscriptionService subscriptionService;

    public SubscriptionController(CurrentUser currentUser, SubscriptionService subscriptionService) {
        this.currentUser = currentUser;
        this.subscriptionService = subscriptionService;
    }

    @Operation(summary = "Daftar langganan saya",
        description = "Urut nextPaymentDate naik lalu id naik; [] bila belum ada. "
            + "Jawaban: 200, 401 UNAUTHORIZED.")
    @GetMapping
    public List<SubscriptionResponse> daftar(@AuthenticationPrincipal Jwt jwt) {
        return subscriptionService.daftar(currentUser.id(jwt));
    }

    /** Id yang bukan angka dijawab 400 oleh GlobalExceptionHandler. */
    @Operation(summary = "Satu langganan",
        description = "Id yang tidak ada dan milik pengguna lain dijawab sama. "
            + "Jawaban: 200, 400 VALIDATION (id bukan angka), 401 UNAUTHORIZED, "
            + "404 SUBSCRIPTION_NOT_FOUND.")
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
            + "membuat UUID dan setiap permintaan membuat langganan baru. "
            + "Jawaban: 201 (baru, header Location), 200 (clientRef sudah ada), "
            + "400 VALIDATION, 401 UNAUTHORIZED.",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
            content = @Content(mediaType = "application/json", examples = {
                @ExampleObject(name = "bulanan", summary = "ACTIVE bulanan (Netflix)",
                    value = SubscriptionExamples.BULANAN),
                @ExampleObject(name = "trial", summary = "Free trial (BR-06, Spotify)",
                    value = SubscriptionExamples.TRIAL),
                @ExampleObject(name = "tahunan", summary = "Tahunan dengan billingMonth (BR-03, Google One)",
                    value = SubscriptionExamples.TAHUNAN)
            })))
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

    @Operation(summary = "Ubah langganan",
        description = "Body berisi seluruh isi langganan (bukan sebagian) ditambah version dari GET "
            + "terakhir. Version yang sudah tidak sama dijawab 409 SUBSCRIPTION_CONFLICT. id, "
            + "clientRef, userId, createdAt, dan updatedAt di body diabaikan. Bila tidak ada yang "
            + "berubah, version dan updatedAt tetap. "
            + "Jawaban: 200, 400 VALIDATION, 401 UNAUTHORIZED, 404 SUBSCRIPTION_NOT_FOUND, "
            + "409 SUBSCRIPTION_CONFLICT.",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
            content = @Content(mediaType = "application/json", examples =
                @ExampleObject(name = "ubahHarga", summary = "Harga Netflix naik (version dari GET terakhir)",
                    value = SubscriptionExamples.UBAH))))
    @PutMapping("/{id}")
    public SubscriptionResponse ubah(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestBody SubscriptionUpdateRequest request) {
        return subscriptionService.ubah(currentUser.id(jwt), id, request);
    }

    @Operation(summary = "Hapus langganan",
        description = "Hapus permanen, 204 tanpa body. Id yang tidak ada, sudah dihapus, atau milik "
            + "pengguna lain dijawab 404. "
            + "Jawaban: 204, 400 VALIDATION, 401 UNAUTHORIZED, 404 SUBSCRIPTION_NOT_FOUND.")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> hapus(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        subscriptionService.hapus(currentUser.id(jwt), id);
        return ResponseEntity.noContent().build();
    }
}
