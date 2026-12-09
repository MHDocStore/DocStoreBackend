package com.docstore.modules.payments.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public class PaymentNotificationDto {

    private String requestId;
    private String paymentId;
    private String status;
    private boolean canceled;
    private BigDecimal amount;
    private BigDecimal confirmedAmount;
    private String currency;
    private String paymentType;
    private LocalDateTime creationDate;
    private Details details;
    private boolean withoutAuthenticate;
    private Map<String, Object> additionalInfo;

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Details {
        private String resultCode;
        private String rrn;
        private String authId;
        private LocalDateTime authDate;
        private String maskedPan;
        private String paymentSystem;

        public String getResultCode() { return resultCode; }
        public void setResultCode(String resultCode) { this.resultCode = resultCode; }
        public String getRrn() { return rrn; }
        public void setRrn(String rrn) { this.rrn = rrn; }
        public String getAuthId() { return authId; }
        public void setAuthId(String authId) { this.authId = authId; }
        public LocalDateTime getAuthDate() { return authDate; }
        public void setAuthDate(LocalDateTime authDate) { this.authDate = authDate; }
        public String getMaskedPan() { return maskedPan; }
        public void setMaskedPan(String maskedPan) { this.maskedPan = maskedPan; }
        public String getPaymentSystem() { return paymentSystem; }
        public void setPaymentSystem(String paymentSystem) { this.paymentSystem = paymentSystem; }
    }

    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }
    public String getPaymentId() { return paymentId; }
    public void setPaymentId(String paymentId) { this.paymentId = paymentId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public boolean isCanceled() { return canceled; }
    public void setCanceled(boolean canceled) { this.canceled = canceled; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public BigDecimal getConfirmedAmount() { return confirmedAmount; }
    public void setConfirmedAmount(BigDecimal confirmedAmount) { this.confirmedAmount = confirmedAmount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getPaymentType() { return paymentType; }
    public void setPaymentType(String paymentType) { this.paymentType = paymentType; }
    public LocalDateTime getCreationDate() { return creationDate; }
    public void setCreationDate(LocalDateTime creationDate) { this.creationDate = creationDate; }
    public Details getDetails() { return details; }
    public void setDetails(Details details) { this.details = details; }
    public boolean isWithoutAuthenticate() { return withoutAuthenticate; }
    public void setWithoutAuthenticate(boolean withoutAuthenticate) { this.withoutAuthenticate = withoutAuthenticate; }
    public Map<String, Object> getAdditionalInfo() { return additionalInfo; }
    public void setAdditionalInfo(Map<String, Object> additionalInfo) { this.additionalInfo = additionalInfo; }
}
