package com.qicard.docstore.modules.installments.aqsati.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

/**
 * Response shape of AQSATI's POST /ThirdParty/api/Integration/ValidatorOfInstallment.
 *
 * <p>Unlike the other two AQSATI endpoints, this one has no {@code succeeded}/{@code code}
 * field — success is signalled by {@code message == "Success"} (OTP was sent), while a
 * rejection reason comes back in {@code error}.
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AqsatiValidatorResponse {

    private Payload data;
    private String message;
    private String error;
    private String succeeded;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Payload {
        private String message;
    }

    public boolean isSuccess() {
        return error == null && ("Success".equalsIgnoreCase(message) || "true".equalsIgnoreCase(succeeded)) ;
    }
}
