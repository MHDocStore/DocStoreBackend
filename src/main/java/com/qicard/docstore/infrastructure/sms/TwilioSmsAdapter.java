package com.qicard.docstore.infrastructure.sms;

import com.twilio.Twilio;
import com.twilio.rest.api.v2010.account.Message;
import com.twilio.type.PhoneNumber;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Twilio adapter — supports both WhatsApp and SMS channels.
 *
 * The channel is controlled by:
 *   sms.channel=whatsapp   → sends via WhatsApp
 *   sms.channel=sms        → sends via regular SMS
 *
 * The ONLY difference between WhatsApp and SMS in Twilio's API
 * is the "whatsapp:" prefix on the phone numbers.
 *
 * WhatsApp:  from = "whatsapp:+14155238886"
 *            to   = "whatsapp:+9647701234567"
 *
 * SMS:       from = "+14155238886"
 *            to   = "+9647701234567"
 */
@Component
@Slf4j
public class TwilioSmsAdapter implements SmsService {

    @Value("${twilio.account.sid}")
    private String accountSid;

    @Value("${twilio.api-key-sid}")
    private String apiKeySid;

    @Value("${twilio.api-key-secret}")
    private String apiKeySecret;

    @Value("${twilio.auth.token}")
    private String authToken;

    @Value("${twilio.phone.number}")
    private String fromNumber;

    /**
     * Channel: "whatsapp" or "sms"
     * Defaults to "whatsapp" — change in .properties without touching code.
     */
    @Value("${sms.channel:whatsapp}")
    private String channel;

    @Value("${twilio.whatsapp.content-sid}")
    private String whatsappContentSid;

    @Value("${otp.expiry.minutes}")
    private String otpValidity;

    @PostConstruct
    public void init() {
        Twilio.init(apiKeySid, apiKeySecret, accountSid);
        log.info("Twilio adapter initialized — channel: {}", channel);
    }

    @Override
    public void sendOtp(String phoneNumber, String otp) {
        try {
            String to   = formatChannelPhone(phoneNumber);
            String from = formatChannelPhone(fromNumber);
            Message message;

            if ("whatsapp".equalsIgnoreCase(channel)) {
                message = sendViaWhatsappTemplate(to, from, otp, otpValidity);
            } else {
                message = sendViaSms(to, from, otp);
            }

            log.info("OTP sent via {} to {} — SID: {}",
                    channel, maskPhone(phoneNumber), message.getSid());

        } catch (Exception e) {
            log.error("Twilio {} delivery failed to {}: {}",
                    channel, maskPhone(phoneNumber), e.getMessage());
            throw new SmsDeliveryException(
                    "Failed to send OTP via " + channel + ": " + e.getMessage(), e
            );
        }
    }

    /**
     * WhatsApp: must use an approved Content Template — free-form text is
     * blocked for first-time recipients (outside the 24h session window).
     * The template's {{1}} variable is filled with the OTP here.
     */
    private Message sendViaWhatsappTemplate(String to, String from, String otp, String validity) {
        if (whatsappContentSid == null || whatsappContentSid.isBlank()) {
            throw new IllegalStateException(
                    "twilio.whatsapp.content-sid is not configured — " +
                            "set it to your approved template's Content SID (starts with 'HX')."
            );
        }

        String contentVariables = "{\"1\":\"" + otp + "\",\"2\":\""+validity+"\"}";

        return Message.creator(
                        new PhoneNumber(to),
                        new PhoneNumber(from),
                        ""   // body is required by the SDK signature but ignored when contentSid is set
                )
                .setContentSid(whatsappContentSid)
                .setContentVariables(contentVariables)
                .create();
    }

    /** SMS: plain free-text body, no template required. */
    private Message sendViaSms(String to, String from, String otp) {
        String body = buildOtpMessage(otp);
        return Message.creator(
                new PhoneNumber(to),
                new PhoneNumber(from),
                body
        ).create();
    }

    /**
     * Adds "whatsapp:" prefix to recipient when channel is WhatsApp.
     *
     * Phone must be E.164 format — international standard:
     *   + countryCode + number (no spaces, no dashes)
     *   Iraq example: +9647701234567
     */
    private String formatChannelPhone(String phoneNumber) {

        if ("whatsapp".equalsIgnoreCase(channel)) {
            return "whatsapp:" + phoneNumber;
        }
        return phoneNumber;
    }

    private String buildOtpMessage(String otp) {
        //TODO add to config table
        return """
            🔐 *DocStore*

            رمز التحقق الخاص بك هو:
            *%s*

            Your verification code is: *%s*

            ⏱ صالح لمدة 5 دقائق / Valid for 5 minutes.
            ⚠️ لا تشارك هذا الرمز مع أحد / Do not share this code.
            """.formatted(otp, otp);
    }

    private String maskPhone(String phone) {
        if (phone == null || phone.length() < 6) return "***";
        return phone.substring(0, 4) + "***" + phone.substring(phone.length() - 3);
    }
}
