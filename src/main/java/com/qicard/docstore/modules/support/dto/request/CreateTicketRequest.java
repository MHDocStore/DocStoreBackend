package com.qicard.docstore.modules.support.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Raise a new support ticket")
public class CreateTicketRequest {

    @NotBlank
    @Schema(description = "Ticket category, e.g. ORDER_ISSUE, PAYMENT_ISSUE, ACCOUNT_ISSUE, PRODUCT_ISSUE, OTHER",
            example = "ORDER_ISSUE")
    private String category;

    @NotBlank
    @Schema(description = "The raiser's description of the problem — becomes the ticket's first message")
    private String description;

    @Schema(description = "Optional — the order this ticket relates to")
    private UUID orderId;
}
