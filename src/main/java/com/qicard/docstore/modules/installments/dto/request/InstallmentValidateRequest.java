package com.qicard.docstore.modules.installments.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InstallmentValidateRequest {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    private String sessionId;

    // countOfMonth is intentionally NOT accepted here — the cart only ever holds one
    // installment item (see CartService.addItem's CART_INSTALLMENT_ITEM_LIMIT guard), and
    // its own installmentMonths (chosen at add-to-cart time) is what's sent to AQSATI.
}
