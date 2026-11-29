package com.einfochips.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record WalletMutationRequest(
		@NotBlank(message = "Operation ID is required") @Size(max = 120, message = "Operation ID must be at most 120 characters") String operationId,

		@NotBlank(message = "Amount is required") @Pattern(regexp = "[0-9]{1,15}(\\.[0-9]{1,4})?", message = "Amount must have up to 15 whole digits and 4 decimal places") String amount,

		@NotBlank(message = "Currency is required") @Pattern(regexp = "[A-Z]{3}", message = "Currency must be a three-letter uppercase code") String currency) {

}
