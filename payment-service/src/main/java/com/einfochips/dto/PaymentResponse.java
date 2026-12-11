package com.einfochips.dto;

import com.einfochips.enums.PaymentStatus;

/** Shows the payment ID and its saved status. */
public record PaymentResponse(Long paymentId, PaymentStatus status, String failureCode) {

}
