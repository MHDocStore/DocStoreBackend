package com.qicard.docstore.modules.installments.enums;

/**
 * FINANCED ("Financed Installment", fixed 10-months plan) and NON_FINANCED ("Non-Financed
 * Installment", doctor-chosen month count) are the two installment plans the system has ever
 * supported. Only NON_FINANCED is shown or used anywhere in the current web/doctor-app flows —
 * FINANCED stays in the codebase for backward compatibility with historical data but is not
 * offered to merchants or doctors.
 *
 * <p>Display labels are owned by the frontend (translated client-side) — this enum carries no
 * display name of its own.
 */
public enum InstallmentType {
    FINANCED,
    NON_FINANCED
}
