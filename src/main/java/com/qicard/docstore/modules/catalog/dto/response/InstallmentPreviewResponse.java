package com.qicard.docstore.modules.catalog.dto.response;

import com.qicard.docstore.modules.catalog.enums.UnitType;
import com.qicard.docstore.modules.installments.enums.InstallmentType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Response for GET /api/v1/catalog/products/{id}/installment-preview
 *
 * Lets the doctor see the full monthly breakdown before going to the cart.
 * Shown in the interactive installment calculator on the product detail screen.
 */
@Data
@Builder
@Schema(description = "Monthly installment breakdown for a product at a given qty and month count")
public class InstallmentPreviewResponse {

    @Schema(description = "Product UUID")
    private UUID productId;

    @Schema(description = "Unit type the calculation is based on")
    private UnitType unitType;

    @Schema(description = "Quantity used in the calculation")
    private int qty;

    @Schema(description = "Number of months used in the calculation")
    private int months;

    @Schema(description = "Merchant settlement type")
    private InstallmentType installmentType;

    // ── Breakdown shown to the doctor ─────────────────────────────────────────

    @Schema(description = "Base cash price for the qty before commission")
    private BigDecimal baseCashPrice;

    @Schema(description = "Commission added on top of the base price (8% or 20% of base)")
    private BigDecimal commissionAmount;

    @Schema(description = "Total the doctor will pay including commission")
    private BigDecimal totalAmountWithCommission;

    @Schema(description = "Monthly salary deduction from Rafidain Bank")
    private BigDecimal monthlyDeduction;

    @Schema(
        description = "Arabic informational note shown below the monthly amount. " +
                      "Example: 'سيتم الاستقطاع الشهري من راتبك في مصرف الرافدين'"
    )
    private String commissionNote;
}
