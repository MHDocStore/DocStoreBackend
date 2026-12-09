package com.qicard.docstore.modules.installments.service;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.modules.installments.aqsati.AqsatiClient;
import com.qicard.docstore.modules.installments.aqsati.dto.AqsatiCreateInstallmentResponse;
import com.qicard.docstore.modules.installments.aqsati.dto.AqsatiCustomerInfoResponse;
import com.qicard.docstore.modules.installments.aqsati.dto.AqsatiValidatorResponse;
import com.qicard.docstore.modules.installments.dto.request.InstallmentConfirmRequest;
import com.qicard.docstore.modules.installments.dto.request.InstallmentValidateRequest;
import com.qicard.docstore.modules.installments.dto.response.InstallmentEligibilityResponse;
import com.qicard.docstore.modules.installments.dto.response.InstallmentValidateResponse;
import com.qicard.docstore.modules.orders.dto.request.CreateOrderRequest;
import com.qicard.docstore.modules.orders.dto.response.CartResponse;
import com.qicard.docstore.modules.orders.dto.response.CartItemResponse;
import com.qicard.docstore.modules.orders.dto.response.OrderResponse;
import com.qicard.docstore.modules.orders.service.CartService;
import com.qicard.docstore.modules.orders.service.OrderService;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.users.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Backend side of the AQSATI "Installment Creation" flow (https://dev.aqsati.iq/) —
 * proxies the 3 AQSATI calls so the Merchant-Key never reaches the app, and lets the app
 * treat each step as a plain call against our own API.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class InstallmentService {

    private final AqsatiClient aqsatiClient;
    private final UserRepository userRepository;
    private final CartService cartService;
    private final OrderService orderService;

    @Value("${aqsati.static-identity:-}")
    private String staticIdentity;


    /** Step 1 — checks eligibility for the current cart using the user's saved QICardID. */
    @Transactional(readOnly = true)
    public InstallmentEligibilityResponse checkEligibility(UUID userId) {
        if(!staticIdentity.startsWith("-")){
            log.info("Installment eligibility (STATIC DEBUG) started: identity={}", staticIdentity);
            AqsatiCustomerInfoResponse response = aqsatiClient.getCustomerInformation(staticIdentity);
            if (!response.isSucceeded() || response.getData() == null) {
                log.warn("Installment eligibility rejected by AQSATI: user={} message={}", userId, response.getMessage());
                throw new DocStoreException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        ApiErrorCodes.INSTALLMENT_NOT_ELIGIBLE,
                        response.getMessage() != null ? response.getMessage() : "Not eligible for installments"
                );
            }
            log.info("Installment eligibility (STATIC DEBUG) raw result: {}", response);

            var product = response.getData().getMerchantInformation() != null
                    ? response.getData().getMerchantInformation().getProductInformation()
                    : null;
            var benefits = response.getData().getMerchantInformation() != null
                    ? response.getData().getMerchantInformation().getBenefitsType()
                    : null;

            log.info("Installment eligible: user={} cartAmount={} months={}", userId);
            return InstallmentEligibilityResponse.builder()
                    .sessionId(response.getData().getSession() != null ? response.getData().getSession().getSessionId() : null)
                    .cartAmount(new BigDecimal(0))
                    .countOfMonth(0)
                    .minCountOfMonth(product != null ? product.getMinCountOfMonth() : null)
                    .maxCountOfMonth(product != null ? product.getMaxCountOfMonth() : null)
                    .repaymentLimit(product != null ? product.getRepaymentLimit() : null)
                    .interestRate(benefits != null ? benefits.getInterestRate() : null)
                    .build();
        }
        log.info("Installment eligibility check started: user={}", userId);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> {
                    String notFoundMsg = "User not found: " + userId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.USER_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.USER_NOT_FOUND, notFoundMsg);
                });

        String qiCardId = user.getProfile() != null ? user.getProfile().getQiCardId() : null;
        if (qiCardId == null || qiCardId.isBlank()) {
            log.warn("Installment eligibility rejected: user={} has no QICardID on their profile", userId);
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.QI_CARD_ID_REQUIRED,
                    "Add your QICardID in your profile before buying in installments"
            );
        }

        CartResponse cart = cartService.getCart(userId);
        if (cart.merchantGroups() == null || cart.merchantGroups().isEmpty()) {
            log.warn("Installment flow rejected: cart is empty for user={}", userId);
            throw new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.CART_EMPTY, "Cart is empty");
        }

        Integer countOfMonth = findCartInstallmentMonths(cart);
        if (countOfMonth == null) {
            log.warn("Installment flow rejected: no installment item (with months) in cart for user={}", userId);
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST, ApiErrorCodes.INVALID_CART_DATA, "No installment item in cart");
        }

        log.debug("Requesting AQSATI customer information: user={} cartAmount={} months={}",
                userId, cart.grandTotal(), countOfMonth);
        AqsatiCustomerInfoResponse response = aqsatiClient.getCustomerInformation(qiCardId);
        if (!response.isSucceeded() || response.getData() == null) {
            log.warn("Installment eligibility rejected by AQSATI: user={} message={}", userId, response.getMessage());
            throw new DocStoreException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    ApiErrorCodes.INSTALLMENT_NOT_ELIGIBLE,
                    response.getMessage() != null ? response.getMessage() : "Not eligible for installments"
            );
        }

        var product = response.getData().getMerchantInformation() != null
                ? response.getData().getMerchantInformation().getProductInformation()
                : null;
        var benefits = response.getData().getMerchantInformation() != null
                ? response.getData().getMerchantInformation().getBenefitsType()
                : null;

        // The cart item's own months (fixed at add-to-cart time) must fall within what
        // AQSATI allows for this customer — otherwise /validate would fail anyway, so
        // catch it here with a clearer signal.
        if (product != null
                && ((product.getMinCountOfMonth() != null && countOfMonth < product.getMinCountOfMonth())
                || (product.getMaxCountOfMonth() != null && countOfMonth > product.getMaxCountOfMonth()))) {
            log.warn("Installment months {} outside AQSATI range [{}, {}]: user={}", countOfMonth,
                    product.getMinCountOfMonth(), product.getMaxCountOfMonth(), userId);
            throw new DocStoreException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    ApiErrorCodes.INSTALLMENT_NOT_ELIGIBLE,
                    "This item's installment duration (" + countOfMonth + " months) is outside what AQSATI allows for this customer"
            );
        }

        log.info("Installment eligible: user={} cartAmount={} months={}", userId, cart.grandTotal(), countOfMonth);
        return InstallmentEligibilityResponse.builder()
                .sessionId(response.getData().getSession() != null ? response.getData().getSession().getSessionId() : null)
                .cartAmount(cart.grandTotal())
                .countOfMonth(countOfMonth)
                .minCountOfMonth(product != null ? product.getMinCountOfMonth() : null)
                .maxCountOfMonth(product != null ? product.getMaxCountOfMonth() : null)
                .repaymentLimit(product != null ? product.getRepaymentLimit() : null)
                .interestRate(benefits != null ? benefits.getInterestRate() : null)
                .build();
    }

    /** Step 2 — locks the amount/months and triggers the OTP SMS to the customer. */
    @Transactional(readOnly = true)
    public InstallmentValidateResponse validate(UUID userId, InstallmentValidateRequest request) {
        if(!staticIdentity.startsWith("-")){
            log.debug("Requesting AQSATI installment validation (OTP SMS): user={} amount={} months={}",
                    userId);
            AqsatiValidatorResponse response = aqsatiClient.validateInstallment(
                    request.getSessionId(), new BigDecimal(1000), 3);

            log.info("Installment validated, OTP sent: user={} amount={} months={}");
            return InstallmentValidateResponse.builder()
                    .message(response.getData() != null ? response.getData().getMessage() : response.getMessage())
                    .build();
        }
        log.info("Installment validate started: user={}", userId);
        // Recompute the amount and months from the live cart — never trust the client for these.
        CartResponse cart = cartService.getCart(userId);
        if (cart.merchantGroups() == null || cart.merchantGroups().isEmpty()) {
            log.warn("Installment flow rejected: cart is empty for user={}", userId);
            throw new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.CART_EMPTY, "Cart is empty");
        }

        Integer countOfMonth = findCartInstallmentMonths(cart);
        if (countOfMonth == null) {
            log.warn("Installment flow rejected: no installment item (with months) in cart for user={}", userId);
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST, ApiErrorCodes.INVALID_CART_DATA, "No installment item in cart");
        }

        log.debug("Requesting AQSATI installment validation (OTP SMS): user={} amount={} months={}",
                userId, cart.grandTotal(), countOfMonth);
        AqsatiValidatorResponse response = aqsatiClient.validateInstallment(
                request.getSessionId(), cart.grandTotal(), countOfMonth);

        if (!response.isSuccess()) {
            log.warn("Installment validate failed: user={} amount={} months={} error={}",
                    userId, cart.grandTotal(), countOfMonth, response.getError() != null ? response.getError() : response.getMessage());
            throw new DocStoreException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    ApiErrorCodes.INSTALLMENT_NOT_ELIGIBLE,
                    response.getError() != null ? response.getError() : response.getMessage()
            );
        }

        log.info("Installment validated, OTP sent: user={} amount={} months={}", userId, cart.grandTotal(), countOfMonth);
        return InstallmentValidateResponse.builder()
                .message(response.getData() != null ? response.getData().getMessage() : response.getMessage())
                .build();
    }

    /** Step 3 — confirms with the OTP, finalizes the AQSATI installment and creates the order. */
    @Transactional
    public OrderResponse confirm(UUID userId, InstallmentConfirmRequest request) {
        if(!staticIdentity.startsWith("-")) {
            // Never log the OTP or AQSATI sessionId.
            log.info("Installment confirm started: user={} addressId={} idempotencyKey={}",
                    userId, request.getAddressId(), request.getIdempotencyKey());
            AqsatiCreateInstallmentResponse response = aqsatiClient.createInstallment(
                    request.getSessionId(), request.getOtp(), request.getNote());

            if (!response.isSucceeded() || response.getData() == null) {
                log.warn("Installment confirm rejected by AQSATI: user={} message={}", userId, response.getMessage());
                throw new DocStoreException(
                        HttpStatus.BAD_REQUEST,
                        ApiErrorCodes.OTP_INVALID,
                        response.getMessage() != null ? response.getMessage() : "Invalid verification code"
                );
            }

            var data = response.getData();
            log.info("Installment confirmed with AQSATI: user={} installmentId={} operationId={} — creating order",
                    userId, data.getInstallmentId(), data.getOperationId());
            try {
                OrderResponse order = OrderResponse.builder()
                                .idempotencyKey(data.toString())
                                .build();
                log.info("Installment order created: user={} installmentId={} operationId={}",
                        userId, data.getInstallmentId(), data.getOperationId());
                return order;
            } catch (RuntimeException e) {
                // AQSATI has already created the installment and cannot be rolled back by our
                // transaction — this needs manual reconciliation, so make it impossible to miss.
                log.error("CRITICAL: AQSATI installment was created but order creation failed — reconcile manually: "
                                + "user={} installmentId={} operationId={} cause={}",
                        userId, data.getInstallmentId(), data.getOperationId(), e.toString(), e);
                throw e;
            }
        }
            // Never log the OTP or AQSATI sessionId.
        log.info("Installment confirm started: user={} addressId={} idempotencyKey={}",
                userId, request.getAddressId(), request.getIdempotencyKey());
        AqsatiCreateInstallmentResponse response = aqsatiClient.createInstallment(
                request.getSessionId(), request.getOtp(), request.getNote());

        if (!response.isSucceeded() || response.getData() == null) {
            log.warn("Installment confirm rejected by AQSATI: user={} message={}", userId, response.getMessage());
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.OTP_INVALID,
                    response.getMessage() != null ? response.getMessage() : "Invalid verification code"
            );
        }

        CreateOrderRequest orderRequest = CreateOrderRequest.builder()
                .addressId(request.getAddressId())
                .paymentType(PaymentType.INSTALLMENT)
                .idempotencyKey(request.getIdempotencyKey())
                .note(request.getNote())
                .build();

        var data = response.getData();
        log.info("Installment confirmed with AQSATI: user={} installmentId={} operationId={} — creating order",
                userId, data.getInstallmentId(), data.getOperationId());
        try {
            OrderResponse order = orderService.createOrder(
                    userId,
                    orderRequest,
                    data.getInstallmentId() != null ? String.valueOf(data.getInstallmentId()) : null,
                    data.getOperationId()
            );
            log.info("Installment order created: user={} installmentId={} operationId={}",
                    userId, data.getInstallmentId(), data.getOperationId());
            return order;
        } catch (RuntimeException e) {
            // AQSATI has already created the installment and cannot be rolled back by our
            // transaction — this needs manual reconciliation, so make it impossible to miss.
            log.error("CRITICAL: AQSATI installment was created but order creation failed — reconcile manually: "
                            + "user={} installmentId={} operationId={} cause={}",
                    userId, data.getInstallmentId(), data.getOperationId(), e.toString(), e);
            throw e;
        }
    }

    /**
     * The cart's single installment item's own installmentMonths (set at add-to-cart time —
     * see CartService.addItem). CART_INSTALLMENT_ITEM_LIMIT guarantees there's at most one,
     * so the first one found is the only one there is.
     */
    private Integer findCartInstallmentMonths(CartResponse cart) {
        return cart.merchantGroups().stream()
                .flatMap(g -> g.items().stream())
                .filter(i -> i.paymentType() == PaymentType.INSTALLMENT)
                .map(CartItemResponse::installmentMonths)
                .filter(java.util.Objects::nonNull)
                .findFirst()
                .orElse(null);
    }
}