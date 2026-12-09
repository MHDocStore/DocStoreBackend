package com.qicard.docstore.infrastructure.push;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.ByteArrayInputStream;
import java.util.Base64;

/**
 * Bootstraps the Firebase Admin SDK from a base64-encoded service account JSON, the same
 * way jwt.private-key/jwt.public-key are supplied — see application-local.properties for
 * how to produce the base64 value.
 *
 * <p>The property is optional: if unset (e.g. a dev box that doesn't need push), the app
 * still boots — {@link FirebaseMessagingHolder#messagingOrNull()} is simply null and
 * {@link FirebasePushNotificationService} no-ops instead of throwing, so a missing
 * credential never takes down order creation/shipping.
 */
@Configuration
@Slf4j
public class FirebaseConfig {

    @Value("${firebase.credentials-base64:}")
    private String credentialsBase64;

    /**
     * The holder bean always exists, even when Firebase isn't configured — only the
     * client it wraps is nullable. See {@link FirebaseMessagingHolder}'s javadoc for why
     * that distinction matters: a {@code @Bean} method returning null directly here would
     * crash startup instead of degrading gracefully.
     */
    @Bean
    public FirebaseMessagingHolder firebaseMessagingHolder() {
        if (credentialsBase64 == null || credentialsBase64.isBlank()) {
            log.warn("[FCM] firebase.credentials-base64 not set — push notifications are disabled");
            return new FirebaseMessagingHolder(null);
        }

        try {
            if (FirebaseApp.getApps().isEmpty()) {
                byte[] decoded = Base64.getDecoder().decode(credentialsBase64);
                FirebaseOptions options = FirebaseOptions.builder()
                        .setCredentials(GoogleCredentials.fromStream(new ByteArrayInputStream(decoded)))
                        .build();
                FirebaseApp.initializeApp(options);
            }
            log.info("[FCM] Firebase Admin SDK initialized");
            return new FirebaseMessagingHolder(FirebaseMessaging.getInstance(FirebaseApp.getInstance()));
        } catch (Exception e) {
            log.error("[FCM] Failed to initialize Firebase Admin SDK — push notifications are disabled: {}", e.getMessage());
            return new FirebaseMessagingHolder(null);
        }
    }
}
