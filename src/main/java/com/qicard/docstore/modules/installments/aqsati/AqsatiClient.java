package com.qicard.docstore.modules.installments.aqsati;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.modules.installments.aqsati.dto.AqsatiCreateInstallmentResponse;
import com.qicard.docstore.modules.installments.aqsati.dto.AqsatiCustomerInfoResponse;
import com.qicard.docstore.modules.installments.aqsati.dto.AqsatiValidatorResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Thin wrapper around AQSATI's "Installment Creation" third-party API
 * (https://dev.aqsati.iq/). Only the three calls needed for that flow are implemented here —
 * see the AQSATI docs for the request/response shape of each.
 */
@Component
@Slf4j
public class AqsatiClient {

    private final RestClient restClient;
    private final String aqsatiBaseUrl;
    private final String merchantKey;
    private final boolean mockEnabled;
    private final ObjectMapper objectMapper;
    private volatile String outboundPublicIp = "unknown";

    public AqsatiClient(
            @Value("${aqsati.base-url}") String baseUrl,
            @Value("${aqsati.merchant-key}") String merchantKey,
            // Dev-only escape hatch while we don't have real AQSATI API access yet — every
            // call below short-circuits to a canned "success" response instead of hitting
            // the network. Must stay false in staging/prod. Toggle via AQSATI_MOCK_ENABLED.
            @Value("${aqsati.mock-enabled:false}") boolean mockEnabled, ObjectMapper objectMapper
    ) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.aqsatiBaseUrl = baseUrl;
        this.merchantKey = merchantKey;
        this.mockEnabled = mockEnabled;
        this.objectMapper = objectMapper;
        log.info("AqsatiClient initialised: baseUrl={} merchantKeyConfigured={} mockEnabled={}",
                baseUrl, merchantKey != null && !merchantKey.isBlank(), mockEnabled);
        if (mockEnabled) {
            log.warn("AQSATI_MOCK_ENABLED=true — all AQSATI calls are faked, nothing reaches the real API");
        }
    }

    /**
     * TEMPORARY debug call: static identity, raw unredacted logging, no DTO parsing, no mock.
     * Remove before prod, it logs sensitive data.
     */
    public String getCustomerInformationRaw(String identity) {
        final String path = "/aqsati/ThirdParty/api/Integration/GetCustomerInformation";

        if (merchantKey == null || merchantKey.isBlank()) {
            throw new DocStoreException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    ApiErrorCodes.NETWORK_ERROR,
                    "AQSATI is not configured (AQSATI_MERCHANT_KEY missing)"
            );
        }
        log.info("AQSATI RAW REQUEST | POST {}{} | outboundPublicIp={} | authHeader=Authorization {} | body={{\"Identity\":\"{}\"}}",
                aqsatiBaseUrl, path, outboundPublicIp,
                merchantKey.trim(), identity);


        final long startNanos = System.nanoTime();
        try {
            return restClient.post()
                    .uri(path)
                    .header("Authorization", merchantKey)
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .body(Map.of("Identity", identity))
                    .exchange((request, response) -> {
                        String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                        log.info("AQSATI RAW RESPONSE | status={} | elapsedMs={} | body={}",
                                response.getStatusCode().value(), elapsedMs(startNanos), body);
                        if (!response.getStatusCode().is2xxSuccessful()) {
                            throw new DocStoreException(
                                    response.getStatusCode().value() == 401
                                            ? HttpStatus.BAD_GATEWAY : HttpStatus.SERVICE_UNAVAILABLE,
                                    ApiErrorCodes.NETWORK_ERROR,
                                    "AQSATI returned HTTP " + response.getStatusCode().value());
                        }
                        return body;
                    });
        } catch (Exception e) {
            log.error("AQSATI RAW CALL FAILED | elapsedMs={} | type={} | error={}",
                    elapsedMs(startNanos), e.getClass().getSimpleName(), e.getMessage(), e);
            throw new DocStoreException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    ApiErrorCodes.NETWORK_ERROR,
                    "Failed to reach AQSATI: " + e.getMessage()
            );
        }
    }

    /** Step 1 — GetCustomerInformation: checks eligibility for a QICard/MasterCard identity. */
    public AqsatiCustomerInfoResponse getCustomerInformation(String identity) {
        log.info("AQSATI step 1 (GetCustomerInformation) started: mock={}", mockEnabled);
        if (mockEnabled) {
            log.debug("AQSATI mock: returning canned customer information");
            return mockCustomerInfo();
        }

        AqsatiCustomerInfoResponse response = post(
                "/aqsati/ThirdParty/api/Integration/GetCustomerInformation",
                new IdentityRequest(identity),
                AqsatiCustomerInfoResponse.class
        );
        log.info("AQSATI step 1 (GetCustomerInformation) finished: responsePresent={} succeeded={} code={}",
                response != null, response != null && response.isSucceeded(),
                response != null ? response.getCode() : null);
        return response;
    }

    /** Step 2 — ValidatorOfInstallment: locks the amount/months and triggers the OTP SMS. */
    public AqsatiValidatorResponse validateInstallment(String sessionId, BigDecimal amount, int countOfMonth) {
        log.info("AQSATI step 2 (ValidatorOfInstallment) started: amount={} months={} mock={}",
                amount, countOfMonth, mockEnabled);
        if (mockEnabled) {
            log.debug("AQSATI mock: returning canned validator response (no OTP actually sent)");
            return mockValidator();
        }

        AqsatiValidatorResponse response = post(
                "/aqsati/ThirdParty/api/Integration/ValidatorOfInstallment",
                new ValidatorRequest(sessionId, amount, countOfMonth, 0),
                AqsatiValidatorResponse.class
        );
        log.info("AQSATI step 2 (ValidatorOfInstallment) finished: responsePresent={} success={}",
                response != null, response != null && response.isSuccess());
        return response;
    }

    /** Step 3 — CreateInstallment: confirms with the OTP and finalizes the installment. */
    public AqsatiCreateInstallmentResponse createInstallment(String sessionId, String otp, String note) {
        log.info("AQSATI step 3 (CreateInstallment) started: hasNote={} mock={}",
                note != null && !note.isBlank(), mockEnabled);
        if (mockEnabled) {
            log.debug("AQSATI mock: returning canned CreateInstallment response");
            return mockCreateInstallment(sessionId);
        }

        AqsatiCreateInstallmentResponse response = post(
                "/aqsati/ThirdParty/api/Integration/CreateInstallment",
                new CreateInstallmentRequest(sessionId, otp, note == null ? "" : note, ""),
                AqsatiCreateInstallmentResponse.class
        );
        log.info("AQSATI step 3 (CreateInstallment) finished: responsePresent={} succeeded={}",
                response != null, response != null && response.isSucceeded());
        return response;
    }


    @PostConstruct
    public void detectOutboundPublicIp() {
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.ipify.org"))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(
                    request,
                    HttpResponse.BodyHandlers.ofString()
            );

            if (response.statusCode() == 200) {
                outboundPublicIp = response.body().trim();
                log.info("Detected public outbound IP: {}", outboundPublicIp);
            } else {
                log.warn("Public outbound IP lookup returned HTTP {} — outboundPublicIp stays '{}'",
                        response.statusCode(), outboundPublicIp);
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Public outbound IP detection was interrupted");
        } catch (Exception e) {
            log.warn("Could not detect public outbound IP: {} ({})",
                    e.getMessage(), e.getClass().getSimpleName());
        }
    }
    // ── Mocks (AQSATI_MOCK_ENABLED=true only) ──────────────────────────────────
    // Plain values, not builders — the response DTOs are mutable Lombok @Data
    // classes with a no-arg constructor (they're also Jackson deserialization
    // targets), so setters are the natural way to fill one in by hand.

    private AqsatiCustomerInfoResponse mockCustomerInfo() {
        var productInfo = new AqsatiCustomerInfoResponse.ProductInformation();
        productInfo.setMinCountOfMonth(1);
        productInfo.setMaxCountOfMonth(Integer.MAX_VALUE);
        productInfo.setRepaymentLimit(BigDecimal.valueOf(10_000_000));

        var benefits = new AqsatiCustomerInfoResponse.BenefitsType();
        benefits.setInterestRate(BigDecimal.valueOf(0.08));
        benefits.setInterestType("Simple");

        var merchantInfo = new AqsatiCustomerInfoResponse.MerchantInformation();
        merchantInfo.setMerchantName("Mock Merchant");
        merchantInfo.setBenefitsType(benefits);
        merchantInfo.setProductInformation(productInfo);

        var session = new AqsatiCustomerInfoResponse.Session();
        session.setSessionId("MOCK-" + UUID.randomUUID());
        session.setCreatedAt(OffsetDateTime.now().toString());
        session.setDateExpiry(OffsetDateTime.now().plusHours(1).toString());

        var data = new AqsatiCustomerInfoResponse.Payload();
        data.setSession(session);
        data.setMerchantInformation(merchantInfo);

        var response = new AqsatiCustomerInfoResponse();
        response.setSucceeded(true);
        response.setData(data);
        response.setMessage("Succeeded");
        response.setCode(0);
        return response;
    }

    private AqsatiValidatorResponse mockValidator() {
        var data = new AqsatiValidatorResponse.Payload();
        data.setMessage("Mock OTP sent");

        var response = new AqsatiValidatorResponse();
        response.setData(data);
        response.setMessage("Success");
        response.setSucceeded("true");
        return response;
    }

    private AqsatiCreateInstallmentResponse mockCreateInstallment(String sessionId) {
        var data = new AqsatiCreateInstallmentResponse.Payload();
        data.setInstallmentId(System.currentTimeMillis());
        data.setOperationId("MOCK-OP-" + UUID.randomUUID());
        data.setSessionId(sessionId);
        data.setDueDate(OffsetDateTime.now().plusDays(30).toString());

        var response = new AqsatiCreateInstallmentResponse();
        response.setSucceeded(true);
        response.setData(data);
        response.setMessage("Succeeded");
        response.setCode(0);
        return response;
    }

    private <T> T post(String path, Object body, Class<T> responseType) {
        if (merchantKey == null || merchantKey.isBlank()) {
            log.error("AQSATI call aborted: merchant key is not configured (AQSATI_MERCHANT_KEY missing) path={}", path);
            throw new DocStoreException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    ApiErrorCodes.NETWORK_ERROR,
                    "AQSATI is not configured (AQSATI_MERCHANT_KEY missing)"
            );
        }
        log.info(
                "Calling AQSATI: path={} outboundPublicIp={}",
                path,
                outboundPublicIp
        );

        log.info(
                "AQSATI REQUEST | method=POST | path={} | headers={} body={}",
                path,
                "Authorization: ***REDACTED***",
                sanitizeJson(body)
        );

        final long startNanos = System.nanoTime();
        try {
            return restClient.post()
                    .uri(path)
                    .header("Authorization", merchantKey)
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((request, response) -> {
                        String responseBody = new String(
                                response.getBody().readAllBytes(),
                                StandardCharsets.UTF_8
                        );

                        int status = response.getStatusCode().value();

                        log.info(
                                "AQSATI RESPONSE | path={} | status={} | elapsedMs={} | body={}",
                                path,
                                status,
                                elapsedMs(startNanos),
                                sanitizeJson(responseBody)
                        );

                        if (!response.getStatusCode().is2xxSuccessful()) {
                            log.warn("AQSATI returned non-2xx: path={} status={}", path, status);
                            throw new RestClientException(
                                    "AQSATI returned HTTP status " + status
                            );
                        }

                        if (responseBody.isBlank()) {
                            log.warn("AQSATI returned an empty body: path={} status={} — caller will receive null",
                                    path, status);
                            return null;
                        }

                        return objectMapper.readValue(
                                responseBody,
                                responseType
                        );
                    });

        } catch (RestClientException e) {
            log.error(
                    "AQSATI CALL FAILED | path={} | elapsedMs={} | error={}",
                    path,
                    elapsedMs(startNanos),
                    e.getMessage(),
                    e
            );

            throw new DocStoreException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    ApiErrorCodes.NETWORK_ERROR,
                    "Failed to reach AQSATI installment service"
            );
        }
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    private String sanitizeJson(Object value) {
        try {
            JsonNode json;

            if (value instanceof String raw) {
                json = objectMapper.readTree(raw);
            } else {
                json = objectMapper.valueToTree(value);
            }

            redactSensitiveFields(json);

            return objectMapper.writeValueAsString(json);

        } catch (Exception e) {
            // Never fall back to logging the unmasked original value — and log only the exception
            // type here, since a parse error's message can quote part of the payload.
            log.warn("Could not sanitize AQSATI payload for logging: {}", e.getClass().getSimpleName());
            return "[JSON omitted: sanitization failed]";
        }
    }

    private void redactSensitiveFields(JsonNode node) {
        if (node instanceof ObjectNode objectNode) {
            Iterator<Map.Entry<String, JsonNode>> fields =
                    objectNode.fields();

            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();

                String key = field.getKey()
                        .replace("_", "")
                        .toLowerCase(Locale.ROOT);

                if (isSensitiveField(key)) {
                    objectNode.put(field.getKey(), "***REDACTED***");
                } else {
                    redactSensitiveFields(field.getValue());
                }
            }

        } else if (node instanceof ArrayNode arrayNode) {
            for (JsonNode item : arrayNode) {
                redactSensitiveFields(item);
            }
        }
    }

    private boolean isSensitiveField(String key) {
        return key.contains("identity")
                || key.equals("otp")
                || key.contains("password")
                || key.contains("token")
                || key.contains("secret")
                || key.contains("authorization")
                || key.contains("merchantkey")
                || key.contains("paymentcard")
                || key.contains("qicardid")
                || key.contains("sessionid")
                || key.contains("phone")
                || key.contains("mobile")
                || key.contains("email");
    }

    private record IdentityRequest(@JsonProperty("Identity") String identity) {}

    private record ValidatorRequest(
            String sessionId,
            BigDecimal amount,
            int countOfMonth,
            @JsonProperty("PlanId") int planId
    ) {}

    private record CreateInstallmentRequest(
            String sessionId,
            @JsonProperty("OTP") String otp,
            @JsonProperty("Note") String note,
            @JsonProperty("PaymentCard") String paymentCard
    ) {}
}