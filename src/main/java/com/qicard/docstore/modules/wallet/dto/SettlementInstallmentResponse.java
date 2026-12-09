package com.qicard.docstore.modules.wallet.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.qicard.docstore.modules.wallet.enums.InstallmentRowStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** One month/row of an order item's settlement schedule. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SettlementInstallmentResponse {
    private UUID id;
    private UUID orderItemId;
    private int seq;
    private LocalDate dueDate;
    // Lombok's getter for `isDateProvisional` is isDateProvisional() (no doubled
    // "is"), which Jackson bean-introspects down to the JSON key
    // "dateProvisional" — silently dropping the leading "is" the API contract
    // promises. Pin the wire name explicitly so it stays "isDateProvisional".
    @JsonProperty("isDateProvisional")
    private boolean isDateProvisional;
    private BigDecimal amount;
    /** Original monthly amount billed, before any settlement-time commission deduction. */
    private BigDecimal grossAmount;
    private BigDecimal commissionShare;
    private InstallmentRowStatus status;
    private OffsetDateTime settledAt;
}
