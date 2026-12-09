package com.qicard.docstore.infrastructure.push;

import com.google.firebase.messaging.FirebaseMessaging;

/**
 * Always-present wrapper around a possibly-absent {@link FirebaseMessaging} client.
 *
 * <p>Constructor-injecting {@code FirebaseMessaging} directly doesn't degrade gracefully
 * when Firebase isn't configured: a {@code @Bean} method that returns null registers a
 * Spring "NullBean" placeholder, and required constructor injection refuses to accept
 * that — it crashes the whole app at startup instead of just disabling push. This wrapper
 * is never itself null, so injecting it always succeeds regardless of whether push is
 * configured; callers just check {@link #messagingOrNull()}.
 */
public record FirebaseMessagingHolder(FirebaseMessaging messagingOrNull) {
}
