package com.einfochips.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record WalletMutationRequest(
		@NotBlank(message = "Operation ID is required") @Size(max = 120, message = "Operation ID must be at most 120 characters") String operationId,

		@NotBlank(message = "Amount is required") @Pattern(regexp = "[0-9]{1,15}(\\.[0-9]{1,4})?", message = "Amount must have up to 15 whole digits and 4 decimal places") @DecimalMin(value = "0", inclusive = false, message = "Amount must be greater than zero") String amount,

		@NotBlank(message = "Currency is required") @Pattern(regexp = "INR|USD|EUR", message = "Currency must be INR, USD, or EUR") String currency,
		@Pattern(regexp = "[0-9a-f]{64}", message = "Payment request hash must be 64 lowercase hexadecimal characters") String paymentRequestHash) {

	/** Keeps direct Wallet calls and existing tests compatible. */
	public WalletMutationRequest(String operationId, String amount, String currency) {
		this(operationId, amount, currency, null);
	}

}
