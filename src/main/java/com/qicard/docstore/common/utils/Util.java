package com.qicard.docstore.common.utils;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

public class Util {

    public static UUID extractUserId(Authentication authentication) {
        Object principal = authentication.getPrincipal();
        if (principal instanceof DocStorePrincipal) {
            DocStorePrincipal docPrincipal = (DocStorePrincipal) principal;
            return docPrincipal.userId();
        }
        throw new IllegalArgumentException("Unexpected principal type: " + principal.getClass());
    }

    /**
     * Derives the per-unit, per-month installment price for a line item, given its real
     * (cash) unit price and the markup rate the doctor pays for spreading payment over
     * {@code months} months.
     *
     * <p>Chosen so that {@code installmentPrice * qty * months} — the total the doctor ends up
     * paying, see {@code SettlementService.freezeItemFinancials} — equals
     * {@code unitPrice * qty * (1 + ratePercent / 100)}, i.e. the real price plus the markup.
     * {@code qty} cancels out of the per-unit price, so it isn't a parameter here.
     *
     * <p>Shared by {@code CartService} (computed once when the item is added to the cart) and
     * anywhere else that needs to preview/recompute the same number.
     */
    public static BigDecimal computeInstallmentPricePerUnit(BigDecimal unitPrice, int months, BigDecimal ratePercent) {
        if (unitPrice == null || months <= 0) {
            throw new IllegalArgumentException("unitPrice must be set and months must be positive");
        }
        BigDecimal rate = ratePercent != null ? ratePercent : BigDecimal.ZERO;
        BigDecimal markedUpTotal = unitPrice.multiply(
                BigDecimal.ONE.add(rate.divide(BigDecimal.valueOf(100))));
        return markedUpTotal.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
    }

    /**
     * Validates the doctor-chosen {@code months} for a 36-months installment plan against the
     * configured {@code [min, max]} bounds (see {@code SettlementService.KEY_MIN_MONTHS_36} /
     * {@code KEY_MAX_MONTHS_36}). Throws the same {@code INVALID_INSTALLMENT_MONTHS} error
     * whether the check happens at cart-add time ({@code CartService}) or at order-creation
     * freeze time ({@code SettlementService.freezeItemFinancials}) — both call sites must agree,
     * since the cart-time check is only a fast-fail preview of the one that actually matters.
     */
    public static void validateInstallment36Months(Integer months, int min, int max) {
        if (months == null || months < min || months > max) {
            throw new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.INVALID_INSTALLMENT_MONTHS,
                    String.format("installmentMonths must be between %d and %d for the 36-months plan", min, max));
        }
    }
}
