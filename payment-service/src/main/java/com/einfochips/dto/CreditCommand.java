package com.einfochips.dto;

/** Tells Wallet which account to credit or refund. */
public record CreditCommand(String eventId, int schemaVersion, Long paymentId, String operationId, Long sourceWalletId,
		Long destinationWalletId, String amount, String currency, String occurredAt, String correlationId,  String paymentRequestHash) {

}
