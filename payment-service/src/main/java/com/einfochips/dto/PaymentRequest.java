package com.einfochips.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

/** Holds the transfer details the client sends. Payment creates the hash. */
public record PaymentRequest(
		@NotNull(message = "Source wallet ID is required") @Positive(message = "Source wallet ID must be positive") Long sourceWalletId,

		@NotNull(message = "Destination wallet ID is required") @Positive(message = "Destination wallet ID must be positive") Long destinationWalletId,

		@NotBlank(message = "Amount is required") @Pattern(regexp = "(?!0+(?:\\.0+)?$)[0-9]{1,15}(?:\\.[0-9]{1,4})?", message = "Amount must be positive, with up to 15 whole digits and 4 decimal places") String amount,

		@NotBlank(message = "Currency is required") @Pattern(regexp = "INR|USD|EUR", message = "Currency must be INR, USD, or EUR") String currency) {

	/** Ensures the sender and receiver are different wallets. */
	@AssertTrue(message = "Source and destination wallets must be different")
	@JsonIgnore
	public boolean isWalletPairValid() {
		return sourceWalletId == null || destinationWalletId == null || !sourceWalletId.equals(destinationWalletId);
	}
}
