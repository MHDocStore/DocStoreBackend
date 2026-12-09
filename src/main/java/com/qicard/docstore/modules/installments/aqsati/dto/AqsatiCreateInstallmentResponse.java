package com.qicard.docstore.modules.installments.aqsati.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.math.BigDecimal;

/** Response shape of AQSATI's POST /ThirdParty/api/Integration/CreateInstallment. */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AqsatiCreateInstallmentResponse {

    private boolean succeeded;
    private Payload data;
    private String message;
    private Integer code;
    private Object errors;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Payload {
        private Long installmentId;
        private BigDecimal amount;
        private BigDecimal amountPerMonth;
        private Integer countOfMonth;
        private Long grantId;
        private String dueDate;
        private String operationId;
        private String sessionId;
    }
}
