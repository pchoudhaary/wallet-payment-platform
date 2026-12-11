package com.einfochips.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreditCommand(@NotNull UUID eventId, @Min(1) @Max(1) int schemaVersion, @Positive long paymentId,
		String operationId, @Positive long sourceWalletId, @Positive long destinationWalletId, String amount,
		String currency, @NotNull OffsetDateTime occurredAt, @NotBlank String correlationId, String paymentRequestHash

) {

	/** Accepts either credit operation for this payment. */
	@AssertTrue(message = "Credit or compensation operation ID must match the payment")
	public boolean isOperationIdValid() {
		String prefix = "PAY-" + paymentId + "-";
		return (prefix + "CREDIT").equals(operationId) || (prefix + "COMPENSATE").equals(operationId);
	}

	/** Checks that the two wallets are different. */
	@AssertTrue(message = "Source and destination wallets must be different")
	public boolean isWalletPairValid() {
		return sourceWalletId != destinationWalletId;
	}

	/** Passes the original hash through the existing mutation validation. */
	public WalletMutationRequest toWalletRequest() {
		return new WalletMutationRequest(operationId, amount, currency, paymentRequestHash);
	}

}
