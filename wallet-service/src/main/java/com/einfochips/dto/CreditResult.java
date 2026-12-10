package com.einfochips.dto;

import java.time.Instant;

import com.einfochips.enums.WalletOperationResult;

public record CreditResult(String eventId, int schemaVersion, long paymentId, String operationId,
		WalletOperationResult result, String reason, Instant occurredAt, String correlationId) {

}
