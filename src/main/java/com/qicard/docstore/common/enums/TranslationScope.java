// com/qicard/docstore/common/enums/TranslationScope.java
package com.qicard.docstore.common.enums;

/**
 * COMMON entries are merged into both MOBILE and WEB responses.
 * MOBILE = doctor app, WEB = merchant/finance/sales/support/admin dashboards.
 */
public enum TranslationScope {
    COMMON,
    MOBILE,
    WEB
}