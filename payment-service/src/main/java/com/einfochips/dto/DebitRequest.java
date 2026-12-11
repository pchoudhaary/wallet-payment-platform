package com.einfochips.dto;

/** Asks Wallet to debit the sender and carries the original payment hash. */
public record DebitRequest(String operationId, String amount, String currency,String paymentRequestHash) {

}
