package com.qicard.docstore.modules.installments.aqsati.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.math.BigDecimal;

/** Response shape of AQSATI's POST /ThirdParty/api/Integration/GetCustomerInformation. */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AqsatiCustomerInfoResponse {

    private boolean succeeded;
    private Payload data;
    private String message;
    private Integer code;
    private Object errors;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Payload {
        private Session session;
        private MerchantInformation merchantInformation;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Session {
        private String sessionId;
        private String dateExpiry;
        private String createdAt;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class MerchantInformation {
        private String merchantName;
        private BenefitsType benefitsType;
        private ProductInformation productInformation;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class BenefitsType {
        private BigDecimal merchantDiscountRate;
        private BigDecimal interestRate;
        private String interestType;
        private String interestCalculationFrequency;
        private BigDecimal subscriptionInterest;
        private String subscriptionCalculationFrequency;
        private BigDecimal insuranceInterest;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ProductInformation {
        private Integer minCountOfMonth;
        private Integer maxCountOfMonth;
        private BigDecimal repaymentLimit;
    }
}
