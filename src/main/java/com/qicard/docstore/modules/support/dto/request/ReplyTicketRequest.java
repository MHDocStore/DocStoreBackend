package com.qicard.docstore.modules.support.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Staff's single reply — posting it closes the ticket")
public class ReplyTicketRequest {

    @NotBlank
    private String body;
}
