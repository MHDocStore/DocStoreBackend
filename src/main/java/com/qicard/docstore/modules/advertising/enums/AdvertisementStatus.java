package com.qicard.docstore.modules.advertising.enums;

/**
 * Lifecycle state of an advertisement banner.
 *
 * <ul>
 *   <li>{@code ACTIVE}   – visible to doctors in the app feed.</li>
 *   <li>{@code INACTIVE} – hidden from doctors but retained in the database.</li>
 * </ul>
 */
public enum AdvertisementStatus {
    ACTIVE,
    INACTIVE
}
