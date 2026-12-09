package com.qicard.docstore.security.jwt;

import com.qicard.docstore.modules.auth.service.AuthService.JwtScope;
import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

/**
 * Issues and verifies RS256 JWTs.
 *
 * Keys are loaded once at startup from application.properties:
 *   jwt.private-key — PKCS8 DER bytes, base64-encoded (strip PEM header/footer before storing)
 *   jwt.public-key  — X.509 DER bytes, base64-encoded
 *
 * JWT payload claims:
 *   sub        — userId (UUID string)
 *   role       — DocStore role nameEn  e.g. "DOCTOR", "MERCHANT"
 *   scope      — JwtScope nameEn       e.g. "NORMAL", "PASSWORD_CHANGE_ONLY"
 *   merchantId — UUID string, present ONLY for MERCHANT role
 *   iat / exp  — issued-at / expiry (15 minutes)
 */
@Service
public class JwtService {

    private static final long   EXPIRY_SECONDS  = 15 * 60L; // 15 minutes
    private static final String CLAIM_ROLE       = "role";
    private static final String CLAIM_SCOPE      = "scope";
    private static final String CLAIM_MERCHANT   = "merchantId";
    private static final String ISSUER = "docstore";

    private final PrivateKey privateKey;
    private final PublicKey  publicKey;

    public JwtService(
            @Value("${jwt.private-key}") String privateKeyBase64,
            @Value("${jwt.public-key}")  String publicKeyBase64
    ) {
        try {
            KeyFactory kf = KeyFactory.getInstance("RSA");

            byte[] privBytes = Base64.getDecoder().decode(privateKeyBase64.trim());
            this.privateKey  = kf.generatePrivate(new PKCS8EncodedKeySpec(privBytes));

            byte[] pubBytes  = Base64.getDecoder().decode(publicKeyBase64.trim());
            this.publicKey   = kf.generatePublic(new X509EncodedKeySpec(pubBytes));

        } catch (Exception e) {
            throw new IllegalStateException(
                    "Failed to load JWT RSA keys — check jwt.private-key / jwt.public-key in application.properties", e
            );
        }
    }

    // -------------------------------------------------------------------------
    // Issue
    // -------------------------------------------------------------------------

    /**
     * Builds and signs a JWT for the given principal.
     *
     * The scope claim is always written so verify() can always read it back —
     * a missing scope claim on an existing token is treated as NORMAL during
     * the transition period (see verify()).
     */
    public String issue(DocStorePrincipal principal) {
        OffsetDateTime now = OffsetDateTime.now();

        var builder = Jwts.builder()
                .issuer(ISSUER)
                .subject(principal.userId().toString())
                .claim(CLAIM_ROLE,  principal.role().name())
                .claim(CLAIM_SCOPE, principal.scope().name())   // always written — never null
                .issuedAt(Date.from(now.toInstant()))
                .expiration(Date.from(now.plusSeconds(EXPIRY_SECONDS).toInstant()))
                .signWith(privateKey);

        // merchantId only included for MERCHANT role — keeps the token lean
        if (principal.merchantId() != null) {
            builder.claim(CLAIM_MERCHANT, principal.merchantId().toString());
        }

        return builder.compact();
    }

    // -------------------------------------------------------------------------
    // Verify
    // -------------------------------------------------------------------------

    /**
     * Parses, signature-validates, and expiry-validates the JWT.
     * Extracts all claims and reconstructs a DocStorePrincipal.
     *
     * Scope fallback: if an older token does not carry the "scope" claim
     * (issued before this field was added), NORMAL is assumed so existing
     * sessions are not suddenly broken.
     *
     * @throws JwtException             if the signature is invalid or the token is tampered with
     * @throws io.jsonwebtoken.ExpiredJwtException if the token has expired
     * @throws IllegalArgumentException if required claims are missing or malformed
     */
    public DocStorePrincipal verify(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(publicKey)
                .requireIssuer(ISSUER)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        String roleRaw = claims.get(CLAIM_ROLE, String.class);
        if (claims.getSubject() == null || roleRaw == null) throw new JwtException("Missing claims");


        UUID     userId     = UUID.fromString(claims.getSubject());
        UserRole role       = UserRole.valueOf(claims.get(CLAIM_ROLE, String.class));
        JwtScope scope      = resolveScope(claims.get(CLAIM_SCOPE, String.class));

        String   mId        = claims.get(CLAIM_MERCHANT, String.class);
        UUID     merchantId = mId != null ? UUID.fromString(mId) : null;

        return new DocStorePrincipal(userId, role, merchantId, scope);
    }

    /**
     * Returns the expiry instant of an otherwise-valid token, for callers that need to
     * bound the lifetime of something (e.g. an SSE connection) to the token's own lifetime.
     *
     * @throws JwtException             if the signature is invalid or the token is tampered with
     * @throws io.jsonwebtoken.ExpiredJwtException if the token has already expired
     */
    public Instant getExpiration(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(publicKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return claims.getExpiration().toInstant();
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    /**
     * Converts the raw "scope" claim string back to a JwtScope enum value.
     *
     * Falls back to NORMAL if the claim is absent (null) or unrecognised —
     * this handles tokens issued before the scope field was introduced.
     */
//    private static JwtScope resolveScope(String raw) {
//        if (raw == null) return JwtScope.NORMAL;
//        try {
//            return JwtScope.valueOf(raw);
//        } catch (IllegalArgumentException e) {
//            // Unknown scope value in an otherwise valid token — treat as NORMAL
//            return JwtScope.NORMAL;
//        }
//    }

    private static JwtScope resolveScope(String raw) {
        try {
            return JwtScope.valueOf(raw);
        }catch (RuntimeException e) {
            throw new JwtException("Invalid scope");
        }   // no silent NORMAL
    }
}