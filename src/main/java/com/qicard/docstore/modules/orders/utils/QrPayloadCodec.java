package com.qicard.docstore.modules.orders.utils;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import org.springframework.http.HttpStatus;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class QrPayloadCodec {

    private QrPayloadCodec() {}

    // ── ENCODE ──────────────────────────────────────────────
    public static String encode(UUID orderId, UUID merchantId, String qrToken) {
        return "orderId=" + enc(orderId.toString())
                + "&merchantId=" + enc(merchantId.toString())
                + "&token=" + enc(qrToken);
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    // ── DECODE ──────────────────────────────────────────────
    public static DecodedQr decode(String rawPayload) {
        Map<String, String> params = new HashMap<>();

        for (String pair : rawPayload.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2) {
                params.put(kv[0], URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
            }
        }

        String orderIdStr = params.get("orderId");
        String merchantIdStr = params.get("merchantId");
        String token = params.get("token");

        if (orderIdStr == null || merchantIdStr == null || token == null) {
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.INVALID_QR_PAYLOAD,
                    "Malformed QR payload"
            );
        }

        UUID orderId;
        UUID merchantId;
        try {
            orderId = UUID.fromString(orderIdStr);
            merchantId = UUID.fromString(merchantIdStr);
        } catch (IllegalArgumentException e) {
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.INVALID_QR_PAYLOAD,
                    "Malformed QR payload"
            );
        }

        return new DecodedQr(orderId, merchantId, token);
    }

    public record DecodedQr(UUID orderId, UUID merchantId, String token) {}
}