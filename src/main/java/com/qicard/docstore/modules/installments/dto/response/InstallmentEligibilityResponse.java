package com.qicard.docstore.modules.installments.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Result of the AQSATI eligibility check for the current cart")
public class InstallmentEligibilityResponse {

    @Schema(description = "AQSATI session id — echo it back on /validate and /confirm")
    private String sessionId;

    @Schema(description = "Cart's grand total — the amount that will be submitted to AQSATI")
    private BigDecimal cartAmount;

    @Schema(description = "Number of months — taken from the cart's installment item, not chosen by the user")
    private Integer countOfMonth;

    private Integer minCountOfMonth;
    private Integer maxCountOfMonth;

    @Schema(description = "Maximum amount AQSATI allows this customer to buy with")
    private BigDecimal repaymentLimit;

    private BigDecimal interestRate;
}
