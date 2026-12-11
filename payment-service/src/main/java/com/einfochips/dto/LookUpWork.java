package com.einfochips.dto;

/** Holds the operation ID to check with Wallet when a result is missing. */
public record LookUpWork(Long paymentId, String operationId, String correlationId) {

}
