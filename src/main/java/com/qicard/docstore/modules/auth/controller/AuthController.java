package com.qicard.docstore.modules.auth.controller;

import com.qicard.docstore.common.base.ApiResponse;
import com.qicard.docstore.modules.auth.dto.request.*;
import com.qicard.docstore.modules.auth.dto.response.*;
import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.auth.service.AuthService;
import com.qicard.docstore.security.jwt.WebAuthCookieService;
import com.qicard.docstore.common.exceptions.DocStoreException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Doctor and Staff authentication endpoints")
public class AuthController {

    private final AuthService authService;
    private final WebAuthCookieService webAuthCookies;

    @GetMapping("/session")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<CurrentSessionResponse>> currentSession(
            @AuthenticationPrincipal DocStorePrincipal principal,
            HttpServletRequest servletRequest) {
        return ResponseEntity.ok(ApiResponse.success(
                authService.currentSession(principal, webAuthCookies.rememberMe(servletRequest))));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // DOCTOR — Registration
    // ─────────────────────────────────────────────────────────────────────────

    @Operation(
            summary = "Initiate Doctor Registration",
            description = """
            Sends a 6-digit WhatsApp OTP (via Twilio) to the provided phone number.
            Use this endpoint only when the doctor does not have an existing account.
            Returns a sessionToken that must be included in the confirm step.
            Rate limited: 5 attempts per 10-minute window per phone number.
            """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "OTP sent successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Phone number already registered — use login instead"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "OTP rate limit exceeded — try again after 10 minutes")
    })
    @PostMapping("/doctor/register/initiate")
    public ResponseEntity<ApiResponse<InitiateOtpResponse>> doctorRegisterInitiate(
            @Valid @RequestBody DoctorRegisterInitiateRequest request,
            @RequestHeader(value = "lang", defaultValue = "en") String lang
            ) {
        return ResponseEntity.ok(ApiResponse.success(authService.doctorRegisterInitiate(request, lang)));
    }

    @Operation(
            summary = "Confirm Doctor Registration",
            description = """
            Verifies the OTP submitted by the doctor.
            Requires the sessionToken returned from the initiate step.
            On success: creates the doctor account and issues a JWT + refresh token.
            The OTP is single-use and expires after 5 minutes.
            """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Account created — JWT issued"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid or expired OTP"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "410", description = "Session token expired or already used")
    })
    @PostMapping("/doctor/register/confirm")
    public ResponseEntity<ApiResponse<AuthTokenResponse>> doctorRegisterConfirm(
            @Valid @RequestBody DoctorRegisterConfirmRequest request,
            @RequestHeader(value = "lang", defaultValue = "en") String lang
            ) {
        return ResponseEntity.status(201).body(ApiResponse.success(authService.doctorRegisterConfirm(request, lang)));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Login
    // ─────────────────────────────────────────────────────────────────────────

    @Operation(
            summary = "Login — Factor 1 (Username + Password)",
            description = """
            Step 1 of user login. Validates username and password (BCrypt).
            On success, sends a 6-digit WhatsApp OTP to the staff member's registered phone.
            Returns a sessionToken (binds OTP to this exact login attempt) and a masked phone number
            so the UI can show "Code sent to +964 *** *** 1234".
            Staff accounts are created by Admin only — no self-registration endpoint exists.
            """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Password valid — OTP sent to registered phone"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Invalid credentials"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Account suspended or not a staff role"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Rate limit exceeded")
    })
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> loginWithUsernameAndPassword(
            @Valid @RequestBody LoginRequest request,
            @RequestHeader(value = "lang", defaultValue = "en") String lang,
            @RequestHeader(value = "platform", required = false) String platform
            ) {
        return ResponseEntity.ok(ApiResponse.success(authService.loginWithUsernameAndPassword(request, lang, platform)));
    }


    @Operation(
            summary = "Login — Factor 2 (WhatsApp OTP)",
            description = """
            Step 2 of uset login. Validates the sessionToken (from Step 1) + the WhatsApp OTP.
            On success, issues a JWT + refresh token.
            If the account has password_change_required = true (first login),
            the JWT will have scope = PASSWORD_CHANGE_ONLY — the only permitted
            action with this token is POST /auth/password/change.
            """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Login successful — JWT + refresh token issued"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "First login — restricted JWT issued (scope=PASSWORD_CHANGE_ONLY)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid or expired OTP"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "410", description = "Session token expired or already used")
    })
    @PostMapping("/verify-otp")
    public ResponseEntity<ApiResponse<AuthTokenResponse>> staffVerifyOtp(
            @Valid @RequestBody VerifyOtpRequest request,
            @RequestHeader(value = "lang", defaultValue = "en") String lang,
            @RequestHeader(value = "platform", required = false) String platform,
            @RequestHeader(value = "remember-me", defaultValue = "false") boolean rememberMe,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
            ) {
        AuthTokenResponse tokens = authService.verifyOtp(request, lang);
        if (webAuthCookies.isWebRequest(platform)) {
            webAuthCookies.write(servletRequest, servletResponse, tokens, rememberMe);
        }
        return ResponseEntity.ok(ApiResponse.success(tokens));
    }


    @Operation(
            summary = "Password Reset — Initiate",
            description = """
            Sends a WhatsApp OTP to the  member's registered phone number to begin a password reset.
            Returns the same response shape whether or not the phone is found (anti-enumeration protection).
            Rate limited: 5 attempts per 10-minute window per phone number.
            """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "OTP sent (or silently dropped — same response)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Rate limit exceeded")
    })
    @PostMapping("/password/reset-initiate")
    public ResponseEntity<ApiResponse<InitiateOtpResponse>> PasswordResetInitiate(
            @Valid @RequestBody StaffPasswordResetInitiateRequest request,
            @RequestHeader(value = "lang", defaultValue = "en") String lang,
            @RequestHeader(value = "platform", required = false) String platform
            ) {
        return ResponseEntity.ok(ApiResponse.success(authService.passwordResetInitiate(request, lang, platform)));
    }

    @Operation(
            summary = "User Password Reset — Confirm",
            description = """
            Validates the OTP + sessionToken (from the initiate step) and sets the new password.
            All active sessions for the  member are revoked after a successful reset
            to force re-login on all devices.
            """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Password reset successful — all sessions revoked"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid or expired OTP / weak password")
    })
    @PostMapping("/password/reset-confirm")
    public ResponseEntity<ApiResponse<AuthTokenResponse>> PasswordResetConfirm(
            @Valid @RequestBody PasswordResetConfirmRequest request,
            @RequestHeader(value = "lang", defaultValue = "en") String lang,
            @RequestHeader(value = "platform", required = false) String platform,
            @RequestHeader(value = "remember-me", defaultValue = "false") boolean rememberMe,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
            ) {
        AuthTokenResponse tokens = authService.passwordResetConfirm(request, lang);
        if (webAuthCookies.isWebRequest(platform)) {
            webAuthCookies.write(servletRequest, servletResponse, tokens, rememberMe);
        }
        return ResponseEntity.ok(ApiResponse.success(tokens));
    }


    @PostMapping("/password/change")
    @PreAuthorize("hasAuthority('SCOPE_PASSWORD_CHANGE_ONLY')")
    public ResponseEntity<ApiResponse<AuthTokenResponse>> PasswordChange(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @Valid @RequestBody PasswordChangeRequest request,
            @RequestHeader(value = "lang", defaultValue = "en") String lang,
            @RequestHeader(value = "platform", required = false) String platform,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
            ) {
        AuthTokenResponse tokens = authService.passwordChange(principal, request, lang);
        if (webAuthCookies.isWebRequest(platform)) {
            webAuthCookies.write(servletRequest, servletResponse, tokens, webAuthCookies.rememberMe(servletRequest));
        }
        return ResponseEntity.ok(ApiResponse.success(tokens));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // SHARED — Token Management & Logout
    // ─────────────────────────────────────────────────────────────────────────

    @Operation(
            summary = "Refresh Access Token",
            description = """
            Rotates the refresh token and issues a new JWT (15-minute expiry).
            The old refresh token is invalidated immediately — single-use rotation.
            The new refresh token resets the 14-day sliding expiry window.
            REUSE DETECTION: if a previously revoked refresh token is submitted,
            ALL sessions for that user are revoked immediately (stolen token mitigation).
            The role and merchantId are read from the sessions table — no extra DB query needed.
            """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "New JWT + new refresh token issued"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Refresh token invalid, expired, or already used")
    })
    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthTokenResponse>> refresh(
            @Valid @RequestBody(required = false) RefreshTokenRequest request,
            @RequestHeader(value = "lang", defaultValue = "en") String lang,
            @RequestHeader(value = "platform", required = false) String platform,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
            ) {
        String cookieToken = webAuthCookies.refreshToken(servletRequest);
        boolean cookieAuth = cookieToken != null || webAuthCookies.isWebRequest(platform);
        if (cookieAuth) {
            if (cookieToken == null) {
                throw DocStoreException.badRequest("Refresh cookie is required for web sessions");
            }
            request = new RefreshTokenRequest();
            request.setRefreshToken(cookieToken);
        }
        if (request == null) {
            throw DocStoreException.badRequest("Refresh token is required");
        }
        try {
            AuthTokenResponse tokens = authService.refresh(request, lang);
            if (cookieAuth) {
                webAuthCookies.write(servletRequest, servletResponse, tokens, webAuthCookies.rememberMe(servletRequest));
            }
            return ResponseEntity.ok(ApiResponse.success(tokens));
        } catch (DocStoreException e) {
            if (cookieAuth && e.getStatus().is4xxClientError()) {
                webAuthCookies.clear(servletRequest, servletResponse);
            }
            throw e;
        }
    }

    @Operation(
            summary = "Logout — Current Device",
            description = """
            Revokes the current session's refresh token.
            The JWT will remain valid until its 15-minute expiry (JWTs are stateless — no server-side blocklist).
            Use this for standard "sign out of this device" behaviour.
            Browser clients may revoke using their HttpOnly refresh cookie; native clients use a Bearer JWT.
            """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Session revoked"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Invalid or expired JWT")
    })
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @Valid @RequestBody(required = false) LogoutRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse) {
        String cookieToken = webAuthCookies.refreshToken(servletRequest);
        boolean cookieAuth = cookieToken != null;
        if (cookieAuth) {
            request = new LogoutRequest();
            request.setRefreshToken(cookieToken);
        }
        if (request != null && request.getRefreshToken() != null && !request.getRefreshToken().isBlank()) {
            authService.logout(request);
        }
        webAuthCookies.clear(servletRequest, servletResponse);
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    @Operation(
            summary = "Logout — All Devices",
            description = """
            Revokes ALL sessions for the currently authenticated user across every device.
            Use this for "sign out everywhere" or after a suspected account compromise.
            Existing JWTs remain valid until their 15-minute expiry (stateless).
            Requires a valid JWT in the Authorization header.
            """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "All sessions revoked"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Invalid or expired JWT")
    })
    @PostMapping("/logout-all")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Void>> logoutAll(HttpServletRequest servletRequest,
                                                        HttpServletResponse servletResponse) {
        authService.logoutAll();
        webAuthCookies.clear(servletRequest, servletResponse);
        return ResponseEntity.ok(ApiResponse.success(null));
    }
}
