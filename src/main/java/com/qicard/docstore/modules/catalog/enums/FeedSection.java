package com.qicard.docstore.modules.catalog.enums;

/**
 * The three sections returned by the catalog home feed.
 *
 * BEST_SELLERS — ranked by confirmed order count (descending)
 * NEW_ARRIVALS — ranked by product created_at (descending)
 * FLASH_SALES  — products that have a discount_price on at least one unit
 */
public enum FeedSection {
    BEST_SELLERS,
    NEW_ARRIVALS,
    FLASH_SALES
}
