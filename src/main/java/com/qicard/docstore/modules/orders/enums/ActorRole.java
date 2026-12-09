package com.qicard.docstore.modules.orders.enums;

/**
 * Role of the actor who triggered a timeline entry. Lets the frontend say "doctor X" vs
 * "merchant store Y" without inferring it from the user object (a merchant's timeline entries
 * store the merchant's {@code User} as actor, but should display as the store).
 *
 * <p>This is a display/attribution concern scoped to the timeline; it is intentionally a small
 * subset of {@link com.qicard.docstore.modules.users.enums.UserRole} plus {@code SYSTEM} for
 * automatic transitions with no human actor.
 */
public enum ActorRole {
    DOCTOR,
    MERCHANT,
    CAPTAIN,
    ADMIN,
    SYSTEM
}
