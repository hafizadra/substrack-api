package com.hafizadra.substrack.api.auth;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.hafizadra.substrack.api.config.OpenApiConfig;
import com.hafizadra.substrack.api.user.UserResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth", description = "Daftar, masuk, dan profil pemilik token (US-01, US-17)")
public class AuthController {

    /**
     * Akun contoh untuk Swagger. Domain .test memang khusus pengujian, jadi tidak
     * pernah menjadi alamat sungguhan. Dipakai register dan login supaya keduanya
     * bisa dicoba berurutan tanpa mengetik.
     */
    private static final String CONTOH_AKUN = """
        {
          "email": "demo@substrack.test",
          "password": "rahasia123"
        }""";

    /**
     * Contoh profil (US-17) untuk akun contoh di atas, berurutan: ubah nama, ubah email,
     * lalu ganti password dengan password akun contoh.
     */
    private static final String CONTOH_NAMA = """
        {
          "displayName": "Budi Santoso"
        }""";

    private static final String CONTOH_HAPUS_NAMA = """
        {
          "displayName": null
        }""";

    private static final String CONTOH_EMAIL = """
        {
          "email": "baru@substrack.test",
          "currentPassword": "rahasia123"
        }""";

    private static final String CONTOH_PASSWORD = """
        {
          "currentPassword": "rahasia123",
          "newPassword": "rahasia456"
        }""";

    private final AuthService authService;
    private final ProfileService profileService;
    private final CurrentUser currentUser;

    public AuthController(AuthService authService, ProfileService profileService, CurrentUser currentUser) {
        this.authService = authService;
        this.profileService = profileService;
        this.currentUser = currentUser;
    }

    /**
     * US-01: daftar akun. Tidak mengembalikan token; aplikasi langsung memanggil
     * login setelah ini supaya token hanya dibuat di satu tempat.
     */
    @Operation(summary = "Daftar akun (US-01)",
        description = "Email disimpan huruf kecil. Password 8–64 karakter dan paling banyak 72 byte. "
            + "Tidak mengembalikan token; lanjutkan dengan login. "
            + "Jawaban: 201, 400 VALIDATION, 409 EMAIL_TAKEN (email sudah digunakan).",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
            content = @Content(mediaType = "application/json",
                examples = @ExampleObject(name = "akunDemo", value = CONTOH_AKUN))))
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    /** US-01 AC3: masuk dan menerima access token JWT (berlaku 7 hari). */
    @Operation(summary = "Masuk dan terima token (US-01 AC3)",
        description = "Salin accessToken dari respons ke tombol Authorize. Token berlaku 7 hari. "
            + "Jawaban: 200, 400 VALIDATION, 401 INVALID_CREDENTIALS (email atau password salah).",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
            content = @Content(mediaType = "application/json",
                examples = @ExampleObject(name = "akunDemo", value = CONTOH_AKUN))))
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    /**
     * Profil pemilik token. Saat method ini dipanggil, token sudah diperiksa oleh
     * Spring Security; {@code jwt} berisi klaim yang sudah terbukti sah. Sejak P.1.1
     * id diambil lewat {@link CurrentUser}, supaya token yang dicabut setelah ganti
     * password (US-17 AC3) ditolak di sini juga.
     */
    @Operation(summary = "Profil pemilik token",
        description = "displayName bernilai null bila belum diisi. Jawaban: 200, 401 UNAUTHORIZED.")
    @GetMapping("/me")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return authService.profil(currentUser.id(jwt));
    }

    /** US-17 PR-2: ubah atau hapus nama tampilan. Tidak memerlukan password. */
    @Operation(summary = "Ubah nama tampilan (US-17)",
        description = "Spasi di tepi dibuang. Teks kosong, null, atau kunci displayName yang tidak "
            + "dikirim ({}) berarti nama dihapus. Maksimal 50 karakter, tanpa baris baru. "
            + "Jawaban: 200 profil, 400 VALIDATION (errors.displayName), 401 UNAUTHORIZED.",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
            content = @Content(mediaType = "application/json",
                examples = {
                    @ExampleObject(name = "ubahNama", value = CONTOH_NAMA),
                    @ExampleObject(name = "hapusNama", value = CONTOH_HAPUS_NAMA)
                })))
    @PatchMapping("/me")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    public UserResponse ubahNama(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateDisplayNameRequest request) {
        return profileService.ubahNamaTampilan(currentUser.id(jwt), request);
    }

    /** US-17 PR-3, PR-4, PR-5: ganti email. Token yang ada tetap berlaku. */
    @Operation(summary = "Ganti email (US-17)",
        description = "Wajib password saat ini. Email dinormalisasi seperti register; email yang sama "
            + "dengan email sekarang dijawab 200 tanpa perubahan. Token tidak berubah. "
            + "Jawaban: 200 profil, 400 VALIDATION (errors.email, errors.currentPassword "
            + "\"Password saat ini salah\"), 401 UNAUTHORIZED, 409 EMAIL_TAKEN.",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
            content = @Content(mediaType = "application/json",
                examples = @ExampleObject(name = "gantiEmail", value = CONTOH_EMAIL))))
    @PutMapping("/me/email")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    public UserResponse ubahEmail(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangeEmailRequest request) {
        return profileService.ubahEmail(currentUser.id(jwt), request);
    }

    /**
     * US-17 PR-6, PR-7: ganti password. Jawabannya token baru; semua token lain milik
     * akun ini (termasuk yang sedang dipakai) ditolak setelahnya.
     */
    @Operation(summary = "Ganti password (US-17)",
        description = "Wajib password saat ini. Password baru mengikuti aturan register (8–64 karakter, "
            + "paling banyak 72 byte) dan harus berbeda dari password saat ini. Jawabannya token baru: "
            + "salin accessToken ke tombol Authorize, karena token lama langsung ditolak 401. "
            + "Jawaban: 200 token baru, 400 VALIDATION (errors.currentPassword, errors.newPassword), "
            + "401 UNAUTHORIZED.",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
            content = @Content(mediaType = "application/json",
                examples = @ExampleObject(name = "gantiPassword", value = CONTOH_PASSWORD))))
    @PutMapping("/me/password")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    public LoginResponse gantiPassword(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChangePasswordRequest request) {
        return profileService.gantiPassword(currentUser.id(jwt), request);
    }
}
