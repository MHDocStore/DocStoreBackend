package com.qicard.docstore.modules.wallet.enums;

/**
 * Settlement list filter dimension, not a stored column. Both values apply
 * only to INSTALLMENT items — CARD payments match neither: FINANCED means
 * MONTHS_10 (bank-financed), NOT_FINANCED means any other installment type
 * (currently MONTHS_36).
 */
public enum FinancedType {
    FINANCED,
    NOT_FINANCED
}
