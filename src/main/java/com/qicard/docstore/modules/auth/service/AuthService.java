package com.qicard.docstore.modules.auth.service;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.common.exceptions.OtpRateLimitExceededException;
import com.qicard.docstore.common.utils.TranslationCacheManager;
import com.qicard.docstore.modules.auth.dto.request.*;
import com.qicard.docstore.modules.auth.dto.response.*;
import com.qicard.docstore.modules.auth.entity.DoctorRegisterOtp;
import com.qicard.docstore.modules.auth.entity.LoginOtp;
import com.qicard.docstore.modules.auth.entity.Session;
import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.auth.repository.DoctorRegisterOtpRepository;
import com.qicard.docstore.modules.auth.repository.LoginOtpRepository;
import com.qicard.docstore.modules.auth.repository.SessionRepository;
import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.users.entity.UserProfile;
import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.enums.UserStatus;
import com.qicard.docstore.modules.users.repository.MerchantRepository;
import com.qicard.docstore.modules.users.repository.UserProfileRepository;
import com.qicard.docstore.modules.users.repository.UserRepository;
import com.qicard.docstore.infrastructure.sms.SmsService;
import com.qicard.docstore.modules.users.service.UserPermissionService;
import com.qicard.docstore.security.jwt.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;

import static com.qicard.docstore.common.exceptions.DocStoreException.forbidden;

/**
 * Core authentication logic — Updated Architecture.
 *
 * Firebase Auth is REMOVED entirely. All OTPs are sent via Twilio WhatsApp
 * through the SmsService interface (TwilioSmsAdapter).
 *
 * Doctor flows  (no password):
 *   Register:  doctorRegisterInitiate  → doctorRegisterConfirm
 *   Login:     doctorLoginInitiate     → doctorLoginConfirm
 *
 * Staff flows (email + password → WhatsApp OTP):
 *   Login:     staffLogin              → staffVerifyOtp
 *   Reset PW:  staffPasswordResetInitiate → PasswordResetConfirm
 *   First PW:  staffPasswordChange  (requires PASSWORD_CHANGE_ONLY scoped JWT)
 *
 * Shared:
 *   refresh / logout / logoutAll
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    // ── Constants ──────────────────────────────────────────────────────────────

    private static final int    OTP_LENGTH              = 6;
    private static final long   OTP_EXPIRY_SECONDS      = 300L;           // 5 minutes
    private static final int    REFRESH_TOKEN_BYTES     = 32;
    private static final long   REFRESH_EXPIRY_SECONDS  = 14L * 24 * 60 * 60; // 14 days
    private static final long   ACCESS_TOKEN_EXPIRY_SEC = 900L;           // 15 minutes
    private static final int    BCRYPT_STRENGTH         = 12;

    @Value("${mock_otp_flag}")
    private boolean mockOtpFlag;
    // ── Dependencies ───────────────────────────────────────────────────────────

    private final JwtService jwtService;
    private final SmsService                  smsService;
    private final OtpRateLimitService         rateLimitService;
    private final SessionService              sessionService;

    private final UserRepository              userRepo;
    private final UserProfileRepository       userProfileRepo;
    private final MerchantRepository          merchantRepo;
    private final DoctorRegisterOtpRepository doctorRegisterOtpRepo;
    private final LoginOtpRepository          loginOtpRepo;
    private final SessionRepository           sessionRepo;
    private final TranslationCacheManager     translationCacheManager;
    private final BCryptPasswordEncoder       passwordEncoder;
    private final UserPermissionService       permissionService;

    // ══════════════════════════════════════════════════════════════════════════
    // DOCTOR — Registration
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Step 1 — Doctor self-registration.
     *
     * Rate-limits by phone. Rejects if phone is already registered (doctors
     * cannot re-register; they must use the login flow instead). Stores
     * registration data + OTP hash in doctor_register_otp so the confirm
     * step is atomic — no partial user row is created until OTP is verified.
     */
    @Transactional
    public InitiateOtpResponse doctorRegisterInitiate(DoctorRegisterInitiateRequest request, String lang) {
        rateLimitService.checkAndIncrement(request.getPhone());

        // Doctors have no separate login endpoint — re-entering their phone here IS
        // their "login". So an existing row for this phone isn't always a duplicate
        // registration: a SUSPENDED/DELETED account must surface its own status
        // message instead of a generic "phone already registered".
        userRepo.findByPhone(request.getPhone()).ifPresent(existing -> {
            if (existing.getStatus() == UserStatus.DELETED) {
                throw new DocStoreException(
                        HttpStatus.FORBIDDEN,
                        ApiErrorCodes.ACCOUNT_DELETED,
                        translationCacheManager.getCommonTranslationValue(ApiErrorCodes.ACCOUNT_DELETED, lang)
                );
            }
            if (existing.getStatus() == UserStatus.SUSPENDED) {
                throw new DocStoreException(
                        HttpStatus.FORBIDDEN,
                        ApiErrorCodes.USER_SUSPENDED,
                        translationCacheManager.getCommonTranslationValue(ApiErrorCodes.USER_SUSPENDED, lang)
                );
            }
            throw new DocStoreException(
                    HttpStatus.CONFLICT,
                    ApiErrorCodes.PHONE_ALREADY_REGISTERED,
                    translationCacheManager.getCommonTranslationValue(ApiErrorCodes.PHONE_ALREADY_REGISTERED, lang)
            );
        });

//        String mockOtp = "111111"; // DUMMY FOR TESTING
        String otp = mockOtpFlag? "111111":generateOtp();
        String otpHash      = passwordEncoder.encode(otp);       // BCrypt — low-entropy defense
        String sessionToken = generateSessionToken();
        String sessionHash  = sha256Hex(sessionToken);           // SHA-256 stored; raw sent to client

        // Invalidate any previous pending registration for this phone
        doctorRegisterOtpRepo.deleteByPhone(request.getPhone());

        DoctorRegisterOtp pending = DoctorRegisterOtp.builder()
                .phone(request.getPhone())
                .otpHash(otpHash)
                .sessionTokenHash(sessionHash)
                .expiresAt(OffsetDateTime.now().plusSeconds(OTP_EXPIRY_SECONDS))
                .used(false)
                .build();

        doctorRegisterOtpRepo.save(pending);

        // Send WhatsApp OTP via Twilio
        if(!mockOtpFlag)
            smsService.sendOtp(request.getPhone(), otp);

        log.info("[AUTH] Doctor register OTP sent to {}", maskPhone(request.getPhone()));

        return InitiateOtpResponse.builder()
                .sessionToken(sessionToken)
                .maskedPhone(null)          // doctor already knows their own phone
                .expiresInSeconds((int) OTP_EXPIRY_SECONDS)
                .build();
    }

    /**
     * Step 2 — Verify OTP, create account, issue tokens.
     *
     * The doctor_register_otp row is the single source of truth for pending
     * registrations. On success it is marked used=true (never deleted — audit trail).
     * The User + UserProfile are created in the same transaction.
     */
    @Transactional(noRollbackFor = {DocStoreException.class, OtpRateLimitExceededException.class})
    public AuthTokenResponse doctorRegisterConfirm(DoctorRegisterConfirmRequest request, String lang) {
        String sessionHash = sha256Hex(request.getSessionToken());

        DoctorRegisterOtp pending = doctorRegisterOtpRepo
                .findBySessionTokenHash(sessionHash)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.GONE,
                        ApiErrorCodes.SESSION_TOKEN_INVALID,
                        translationCacheManager.getCommonTranslationValue(ApiErrorCodes.SESSION_TOKEN_INVALID, lang)
                ));

        validateOtpRow(pending.isUsed(), pending.getExpiresAt(), lang);
        rateLimitService.checkAndIncrement("verify:" + pending.getId());
        validateOtp(request.getOtp(), pending.getOtpHash());

        // Mark as used — single-use guarantee
        pending.setUsed(true);
        doctorRegisterOtpRepo.save(pending);

        // Create User
        User user = User.builder()
                .phone(pending.getPhone())
                .role(UserRole.DOCTOR)
                .status(UserStatus.PENDING)         // profile setup completes onboarding
                .passwordChangeRequired(false)
                .build();

        if (request.getFcmToken() != null && !request.getFcmToken().isBlank()) {
            user.updateFcmToken(request.getFcmToken());
        }

        // Create UserProfile stub — doctor fills the rest in the profile setup screen
        UserProfile profile = UserProfile.builder()
                .user(user)
                .build();
        userProfileRepo.save(profile);

        user.setProfile(profile);
        user = userRepo.save(user);

        Set<String> features = permissionService.getFeaturesForUser(user.getId());

        log.info("[AUTH] Doctor registered successfully: userId={}", user.getId());

        return issueTokens(user, null, JwtScope.NORMAL, user.getProfile().getFullName(), features);
    }

    // ══════════════════════════════════════════════════════════════════════════
    // Login (Factor 1: username + password)
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Factor 1 — Validate username + password, then send WhatsApp OTP for Factor 2.
     *
     * there is no self-registration path for staff.
     */
    @Transactional(noRollbackFor = {DocStoreException.class, OtpRateLimitExceededException.class})
    public LoginResponse loginWithUsernameAndPassword(LoginRequest request, String lang, String platform) {

        // Always take the same time path regardless of whether the email exists
        // to prevent timing-based user enumeration
        User user = null;
        if(request.getUsername().contains("@")){
            //the user logged-in using email
            user = userRepo.findByEmail(request.getUsername())
                    .orElseThrow(() -> new DocStoreException(
                            HttpStatus.UNAUTHORIZED,
                            ApiErrorCodes.INVALID_CREDENTIALS,
                            translationCacheManager.getCommonTranslationValue(ApiErrorCodes.INVALID_CREDENTIALS, lang)
                    ));

        }else{
            //the user logged-in using phone
            user = userRepo.findByPhone(request.getUsername())
                    .orElseThrow(() -> new DocStoreException(
                            HttpStatus.UNAUTHORIZED,
                            ApiErrorCodes.INVALID_CREDENTIALS,
                            translationCacheManager.getCommonTranslationValue(ApiErrorCodes.INVALID_CREDENTIALS, lang)
                    ));
        }

        if( platform.equals("web") && user.getRole() == UserRole.DOCTOR
            || platform.equals("mobile") && user.getRole() != UserRole.DOCTOR
        ){
            throw new DocStoreException(
                    HttpStatus.FORBIDDEN,
                    ApiErrorCodes.FORBIDDEN,
                    translationCacheManager.getCommonTranslationValue(ApiErrorCodes.FORBIDDEN, lang)
            );
        }
        assertUserActive(user);

        rateLimitService.checkAndIncrement(request.getUsername());

        if (user.getRole() != UserRole.DOCTOR && !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new DocStoreException(HttpStatus.UNAUTHORIZED,
                    ApiErrorCodes.INVALID_CREDENTIALS,
                    translationCacheManager.getCommonTranslationValue(ApiErrorCodes.INVALID_CREDENTIALS, lang));
        }

//        String mockOtp          = "111111"; //generateOtp() DUMMY FOR TESTING;
        String otp          = mockOtpFlag? "111111": generateOtp();
        String otpHash      = passwordEncoder.encode(otp);
        String sessionToken = generateSessionToken();
        String sessionHash  = sha256Hex(sessionToken);

        loginOtpRepo.markAllUsedByUserId(user.getId());

        LoginOtp loginOtp = LoginOtp.builder()
                .user(user)
                .otpHash(otpHash)
                .sessionTokenHash(sessionHash)
                .expiresAt(OffsetDateTime.now().plusSeconds(OTP_EXPIRY_SECONDS))
                .used(false)
                .build();
        loginOtpRepo.save(loginOtp);

        if(!mockOtpFlag)
            smsService.sendOtp(user.getPhone(), otp);

        log.info("[AUTH]  Factor 1 passed, OTP sent: userId={}", user.getId());

        return LoginResponse.builder()
                .sessionToken(sessionToken)
                .maskedPhone(user.getPhone())
                .expiresInSeconds((int) OTP_EXPIRY_SECONDS)
                .build();
    }

    // ══════════════════════════════════════════════════════════════════════════
    // STAFF — Login (Factor 2: WhatsApp OTP)
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Factor 2 — Validate sessionToken + OTP, issue JWT.
     *
     * If password_change_required = true (first login), issues a JWT with
     * scope = PASSWORD_CHANGE_ONLY. The  member must call
     * POST /auth//password/change before they can do anything else.
     *
     * email is included in the request as a second binding factor —
     * a stolen sessionToken alone is not enough.
     */
    @Transactional(noRollbackFor = {DocStoreException.class, OtpRateLimitExceededException.class})
    public AuthTokenResponse verifyOtp(VerifyOtpRequest request, String lang) {
        String sessionHash = sha256Hex(request.getSessionToken());

        LoginOtp loginOtp = loginOtpRepo
                .findBySessionTokenHash(sessionHash)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.GONE,
                        ApiErrorCodes.SESSION_EXPIRED,
                        translationCacheManager.getCommonTranslationValue(ApiErrorCodes.SESSION_EXPIRED, lang)
                ));

        // Second binding factor — sessionToken alone is insufficient
        if (!loginOtp.getUser().getPhone().equalsIgnoreCase(request.getPhone())) {
            throw new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.OTP_INVALID, translationCacheManager.getCommonTranslationValue(ApiErrorCodes.OTP_INVALID, lang));
        }

        validateOtpRow(loginOtp.isUsed(), loginOtp.getExpiresAt(), lang);
        rateLimitService.checkAndIncrement("verify:" + loginOtp.getId());
        validateOtp(request.getOtp(), loginOtp.getOtpHash());

        loginOtp.setUsed(true);
        loginOtpRepo.save(loginOtp);

        User user = loginOtp.getUser();
        assertUserActive(user);

        if (request.getFcmToken() != null && !request.getFcmToken().isBlank()) {
            user.updateFcmToken(request.getFcmToken());
        }

        UUID merchantId = resolveMerchantId(user);

        JwtScope scope = user.isPasswordChangeRequired() ? JwtScope.PASSWORD_CHANGE_ONLY : JwtScope.NORMAL;

        Set<String> features = permissionService.getFeaturesForUser(user.getId());

        log.info("[AUTH] logged in: userId={}, role={}, scope={}", user.getId(), user.getRole(), scope);

        return issueTokens(user, merchantId, scope, user.getProfile().getFullName(), features);
    }

    // ══════════════════════════════════════════════════════════════════════════
    // Password Reset
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Step 1 — Send WhatsApp OTP to user's registered phone for a password reset.
     *
     * Returns the same shape whether the phone is found or not(anti-enumeration).
     */
    @Transactional
    public InitiateOtpResponse passwordResetInitiate(StaffPasswordResetInitiateRequest request, String lang, String platform) {
        // Count attempts before looking up the account so this public endpoint
        // cannot be used to enumerate phone numbers without hitting the limiter.
        rateLimitService.checkAndIncrement(request.getPhone());

        User user = userRepo.findByPhone(request.getPhone()).orElse(null);
        if (user == null) {
            return resetInitiateResponse(request.getPhone(), generateSessionToken());
        }

        // Check if web platform trying to reset password for a doctor
        if ("web".equals(platform) && user.getRole() == UserRole.DOCTOR) {
            return resetInitiateResponse(request.getPhone(), generateSessionToken());
        }

        //Generate OTP and session token
//        String mockOtp          = "111111"; // DUMMY FOR TESTING
        String otp = mockOtpFlag? "111111":generateOtp();
        String otpHash = passwordEncoder.encode(otp);
        String sessionToken = generateSessionToken();
        String sessionHash = sha256Hex(sessionToken);

        // Mark all existing OTPs as used for this user
        loginOtpRepo.markAllUsedByUserId(user.getId());

        // Save new OTP
        LoginOtp loginOtp = LoginOtp.builder()
                .user(user)
                .otpHash(otpHash)
                .sessionTokenHash(sessionHash)
                .expiresAt(OffsetDateTime.now().plusSeconds(OTP_EXPIRY_SECONDS))
                .used(false)
                .build();
        loginOtpRepo.save(loginOtp);

        // Send OTP via SMS (commented for testing)
        if(!mockOtpFlag)
            smsService.sendOtp(request.getPhone(), otp);

        log.info("[AUTH] Password reset OTP sent for user: userId={}, platform={}", user.getId(), platform);

        return resetInitiateResponse(request.getPhone(), sessionToken);
    }

    private InitiateOtpResponse resetInitiateResponse(String phone, String sessionToken) {
        return InitiateOtpResponse.builder()
                .sessionToken(sessionToken)
                .maskedPhone(maskPhone(phone))
                .expiresInSeconds((int) OTP_EXPIRY_SECONDS)
                .build();
    }
    /**
     * Step 2 — Verify OTP, set new password, revoke all sessions.
     * <p>
     * All active sessions are revoked to force re-login on every device
     * after a password reset — standard security practice.
     *
     * @return
     */
    @Transactional(noRollbackFor = {DocStoreException.class, OtpRateLimitExceededException.class})
    public AuthTokenResponse passwordResetConfirm(PasswordResetConfirmRequest request, String lang) {
        String sessionHash = sha256Hex(request.getSessionToken());

        LoginOtp loginOtp = loginOtpRepo
                .findBySessionTokenHash(sessionHash)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.BAD_REQUEST,
                        ApiErrorCodes.OTP_INVALID,
                        translationCacheManager.getCommonTranslationValue(ApiErrorCodes.OTP_INVALID, lang)
                ));

        validateOtpRow(loginOtp.isUsed(), loginOtp.getExpiresAt(), lang);
        rateLimitService.checkAndIncrement("reset-verify:" + loginOtp.getId());
        validateOtp(request.getOtp(), loginOtp.getOtpHash());

        loginOtp.setUsed(true);
        loginOtpRepo.save(loginOtp);

        User user = loginOtp.getUser();
        validatePasswordStrength(request.getNewPassword(), lang);

        assertUserActive(user);

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        user.setPasswordChangeRequired(false);
        userRepo.save(user);

        // Revoke all sessions — force re-login on all devices
        sessionRepo.revokeAllByUserId(user.getId());

        UUID merchantId = resolveMerchantId(user);
        JwtScope scope = JwtScope.NORMAL; // Password reset complete, so NORMAL scope
        Set<String> features = permissionService.getFeaturesForUser(user.getId());


        log.info("[AUTH]  password reset complete: userId={}", user.getId());
        return issueTokens(user, merchantId, scope, user.getProfile().getFullName(), features);
    }

    // ══════════════════════════════════════════════════════════════════════════
    // First-Login Forced Password Change
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Allows a user to replace their Admin-issued temporary password.
     *
     * Only reachable with a JWT whose scope = PASSWORD_CHANGE_ONLY.
     * The //@PreAuthorize on the controller handles the scope gate.
     * On success, a full-access JWT + refresh token is issued and the
     * password_change_required flag is cleared.
     */
    @Transactional
    public AuthTokenResponse passwordChange(DocStorePrincipal principal, PasswordChangeRequest request, String lang) {

        User user = userRepo.findById(principal.userId()).orElseThrow(() -> new DocStoreException(
                HttpStatus.NOT_FOUND,
                ApiErrorCodes.USER_NOT_FOUND,
                translationCacheManager.getCommonTranslationValue(ApiErrorCodes.USER_NOT_FOUND, lang)
        ));

        if (principal.scope() != JwtScope.PASSWORD_CHANGE_ONLY || !user.isPasswordChangeRequired()) throw forbidden(lang);
        assertUserActive(user);

        validatePasswordStrength(request.getNewPassword(), lang);

        // Prevent setting the same password as the current temporary one
        if (passwordEncoder.matches(request.getNewPassword(), user.getPasswordHash())) {
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.SAME_PASSWORD,
                    translationCacheManager.getCommonTranslationValue(ApiErrorCodes.SAME_PASSWORD, lang)
            );
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        user.setPasswordChangeRequired(false);
        userRepo.save(user);

        // Revoke the restricted-scope session so it cannot be reused
        sessionRepo.revokeAllByUserId(user.getId());

        UUID merchantId = resolveMerchantId(user);

        Set<String> features = permissionService.getFeaturesForUser(user.getId());

        log.info("[AUTH]  first-login password changed: userId={}", user.getId());

        // Issue full-access tokens
        return issueTokens(user, merchantId, JwtScope.NORMAL, user.getProfile().getFullName(), features);
    }

    // ══════════════════════════════════════════════════════════════════════════
    // SHARED — Token Refresh
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Rotates the refresh token.
     *
     * The old token is invalidated on every use (single-use rotation).
     * REUSE DETECTION: if a revoked token is submitted, ALL sessions for
     * that user are immediately revoked — this indicates a stolen token.
     *
     * role and merchantId are read from the sessions table to avoid
     * an extra DB round-trip to the users table on every refresh.
     */
    @Transactional(noRollbackFor = {DocStoreException.class, OtpRateLimitExceededException.class})
    public AuthTokenResponse refresh(RefreshTokenRequest request, String lang) {
        String hash = sha256Hex(request.getRefreshToken());

        Session session = sessionRepo.findByRefreshTokenHash(hash)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.UNAUTHORIZED,
                        ApiErrorCodes.REFRESH_TOKEN_INVALID,
                        translationCacheManager.getCommonTranslationValue(ApiErrorCodes.REFRESH_TOKEN_INVALID, lang)
                ));

        // Reuse detection — potential token theft
        if (session.isRevoked()) {
            sessionRepo.revokeAllByUserId(session.getUser().getId());
            log.warn("[AUTH][SECURITY] Refresh token reuse detected — all sessions revoked: userId={}", session.getUser().getId());
            throw new DocStoreException(
                    HttpStatus.UNAUTHORIZED,
                    ApiErrorCodes.REFRESH_TOKEN_REUSED,
                    translationCacheManager.getCommonTranslationValue(ApiErrorCodes.REFRESH_TOKEN_REUSED, lang)
            );
        }

        if (OffsetDateTime.now().isAfter(session.getExpiresAt())) {
            throw new DocStoreException(HttpStatus.UNAUTHORIZED, ApiErrorCodes.REFRESH_TOKEN_EXPIRED, translationCacheManager.getCommonTranslationValue(ApiErrorCodes.REFRESH_TOKEN_EXPIRED, lang));
        }

        // Revoke old session (rotation)
        sessionService.revokeSession(session);

        // Read role + merchantId from session row — no extra user query needed
        User user       = session.getUser();
        UUID merchantId = session.getMerchantId();

        // Biometric/silent re-auth goes through this endpoint rather than verifyOtp, so this
        // is also where its FCM token gets refreshed.
        if (request.getFcmToken() != null && !request.getFcmToken().isBlank()) {
            user.updateFcmToken(request.getFcmToken());
        }

        log.info("[AUTH] Token refreshed: userId={}", user.getId());

        return issueTokens(user, merchantId, JwtScope.NORMAL, user.getProfile().getFullName(), null);
    }

    // ══════════════════════════════════════════════════════════════════════════
    // SHARED — Logout
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Revokes the single session identified by the provided refresh token.
     * Idempotent — no error if the token is not found or already revoked.
     */
    @Transactional
    public void logout(LogoutRequest request) {
        String hash = sha256Hex(request.getRefreshToken());
        sessionRepo.revokeByRefreshTokenHash(hash);
        // No error if token not found — idempotent logout
        log.info("[AUTH] Session revoked via logout");
    }

    @Transactional(readOnly = true)
    public CurrentSessionResponse currentSession(DocStorePrincipal principal, boolean rememberMe) {
        User user = userRepo.findById(principal.userId())
                .orElseThrow(() -> DocStoreException.notFound("User not found"));
        String displayName = principal.merchantId() == null
                ? userProfileRepo.findByUserId(user.getId())
                    .map(UserProfile::getFullName)
                    .orElse("")
                : merchantRepo.findByUserId(user.getId())
                    .map(merchant -> merchant.getStoreName())
                    .orElse("");
        return new CurrentSessionResponse(
                user.getId(),
                principal.merchantId(),
                user.getRole().name(),
                user.getStatus(),
                displayName,
                permissionService.getFeaturesForUser(user.getId()),
                rememberMe);
    }

    /**
     * Revokes ALL sessions for the currently authenticated user.
     * Existing JWTs remain valid until their 15-minute expiry (stateless).
     */
    @Transactional
    public void logoutAll() {
        DocStorePrincipal principal = currentPrincipal();
        sessionRepo.revokeAllByUserId(principal.userId());
        log.info("[AUTH] All sessions revoked: userId={}", principal.userId());
    }

    // ══════════════════════════════════════════════════════════════════════════
    // PRIVATE HELPERS
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Issues a JWT + refresh token pair, persists a new session row,
     * and builds the AuthTokenResponse returned to the client.
     */
    private AuthTokenResponse issueTokens(User user, UUID merchantId, JwtScope scope, String merchantName
            , Set<String> features) {
        DocStorePrincipal principal = new DocStorePrincipal(user.getId(), user.getRole(), merchantId, scope);
        String jwt = jwtService.issue(principal);

        String rawRefresh   = generateRefreshToken();
        String refreshHash  = sha256Hex(rawRefresh);
        OffsetDateTime exp  = OffsetDateTime.now().plusSeconds(REFRESH_EXPIRY_SECONDS);

        sessionService.createSession(user, refreshHash, null, exp, null, merchantId);

        return AuthTokenResponse.builder()
                .accessToken(jwt)
                .expiresIn((int) ACCESS_TOKEN_EXPIRY_SEC)
                .refreshToken(rawRefresh)
                .scope(scope.name())
                .role(user.getRole().name())
                .userStatus(user.getStatus())
                .userId(user.getId())
                .merchantId(merchantId)
                .merchantName(merchantName)
                .grantedFeatures(features)
                .build();
    }

    /**
     * Validates that the OTP row has not been used and has not expired.
     * Both checks throw the same generic message to avoid information leakage.
     */
    private void validateOtpRow(boolean used, OffsetDateTime expiresAt,String lang) {
        if (used) {
            throw new DocStoreException(
                    HttpStatus.GONE,
                    ApiErrorCodes.SESSION_TOKEN_REUSED,
                    translationCacheManager.getCommonTranslationValue(ApiErrorCodes.SESSION_TOKEN_REUSED, lang));
        }
        if (OffsetDateTime.now().isAfter(expiresAt)) {
            throw new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.OTP_INVALID,
                    translationCacheManager.getCommonTranslationValue(ApiErrorCodes.OTP_INVALID, lang));
        }
    }

    /**
     * Validates the raw OTP against its BCrypt hash.
     * BCrypt's inherent slowness is the defense against brute force on
     * low-entropy 6-digit inputs (rate limiting is the primary defense).
     */
    private void validateOtp(String rawOtp, String storedHash) {
        if (!passwordEncoder.matches(rawOtp, storedHash)) {
            throw new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.OTP_INVALID, "Invalid or expired verification code.");
        }
    }

    /**
     * Asserts that the user's account is ACTIVE (not suspended, not pending suspension).
     * PENDING users (doctors who just registered but haven't completed profile) are allowed
     * through — they need to be logged in to complete their profile.
     */
    private void assertUserActive(User user) {
        if (user.getStatus() == UserStatus.SUSPENDED) {
            throw new DocStoreException(HttpStatus.FORBIDDEN, ApiErrorCodes.USER_SUSPENDED, "Your account has been suspended. Please contact support.");
        }else if (user.getStatus() == UserStatus.DELETED) {
            throw new DocStoreException(HttpStatus.FORBIDDEN, ApiErrorCodes.ACCOUNT_DELETED, "Your account has been deleted. Please contact support.");
        }
    }

    /**
     * Returns the merchantId UUID if the user is a MERCHANT; null otherwise.
     * Uses the MerchantRepository to resolve the merchant record from the userId.
     */
    private UUID resolveMerchantId(User user) {
        if (user.getRole() == UserRole.MERCHANT) {
            return merchantRepo.findByUserId(user.getId())
                    .map(m -> m.getId())
                    .orElse(null);
        }
        return null;
    }

    /**
     * Pulls the authenticated DocStorePrincipal from Spring's SecurityContext.
     * Safe to call only inside endpoints that are behind //@PreAuthorize.
     */
    private DocStorePrincipal currentPrincipal() {
        return (DocStorePrincipal) SecurityContextHolder.getContext()
                .getAuthentication()
                .getPrincipal();
    }

    /**
     * Generates a cryptographically secure random 6-digit OTP.
     * SecureRandom is used — Math.random() is never acceptable for OTPs.
     */
    private static String generateOtp() {
        int value = new SecureRandom().nextInt(900_000) + 100_000; // always 6 digits
        return String.valueOf(value);
    }

    /**
     * Generates a cryptographically secure 256-bit session token (Base64URL encoded).
     * This raw value is sent to the client. The SHA-256 hash is stored in the DB.
     */
    private static String generateSessionToken() {
        byte[] bytes = new byte[32]; // 256 bits
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Generates a cryptographically secure 256-bit refresh token (Base64URL encoded).
     * This raw value is sent to the client. The SHA-256 hash is stored in the DB.
     */
    private static String generateRefreshToken() {
        byte[] bytes = new byte[REFRESH_TOKEN_BYTES];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * SHA-256 hex hash.
     * Used for:
     *   - refresh token storage (never store raw tokens in DB)
     *   - session token storage (never store raw tokens in DB)
     *
     * SHA-256 is appropriate here because the inputs are already
     * cryptographically random (high entropy) — BCrypt is not needed.
     */
    public static String sha256Hex(String input) {
        try {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    /**
     * Masks a phone number for display in the UI.
     * +9647801234567 → +964 *** *** 4567
     * Keeps the country code and last 4 digits visible.
     */
    private static String maskPhone(String phone) {
        if (phone == null || phone.length() < 8) return "***";
        String last4 = phone.substring(phone.length() - 4);
        // Keep country code (+964 = 4 chars) + space + masked middle + last 4
        String countryCode = phone.startsWith("+") ? phone.substring(0, 4) : "";
        return countryCode + " *** *** " + last4;
    }

    /**
     * Basic password strength validation.
     * Minimum 8 characters. Additional rules (uppercase, digit, special char)
     * should be agreed with the client and added here.
     */
    private static void validatePasswordStrength(String password, String lang) {
        TranslationCacheManager cacheManager = new TranslationCacheManager();
        if (password == null || password.length() < 8) {
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.WEAK_PASSWORD,
                    cacheManager.getCommonTranslationValue(ApiErrorCodes.PHONE_ALREADY_REGISTERED, lang)
            );
        }
    }

    // ── Enum for JWT scope ────────────────────────────────────────────────────

    /**
     * Scope embedded in the JWT payload.
     *
     * NORMAL               — full access per the user's role
     * PASSWORD_CHANGE_ONLY — only POST /auth/password/change is permitted
     *                        (issued on first login when password_change_required = true)
     */
    public enum JwtScope {
        NORMAL,
        PASSWORD_CHANGE_ONLY
    }
}
