package com.qicard.docstore.infrastructure.sms;

/**
 * SMS abstraction — your backend uses this to send OTP messages to staff.
 * (Doctors get OTPs from Firebase SDK directly — this interface is NOT used for doctors.)
 *
 * Two implementations exist:
 *   1. FirebaseSmsAdapter  — uses Firebase Auth REST API to send SMS (primary)
 *   2. TwilioSmsAdapter    — uses Twilio (fallback if Firebase fails in Iraq)
 *
 * The active implementation is chosen in SmsConfig based on the property:
 *   sms.provider=firebase   (or "twilio")
 *
 * This interface makes it trivial to swap providers without touching any service logic.
 */
public interface SmsService {

    /**
     * Send a 6-digit OTP to a phone number.
     *
     * @param phoneNumber  E.164 format preferred: +9647701234567
     * @param otp          The raw 6-digit OTP string (not hashed)
     * @throws SmsDeliveryException if the SMS could not be sent after retries
     */
    void sendOtp(String phoneNumber, String otp);
}