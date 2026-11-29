package com.einfochips.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateWalletRequest(
		    @NotBlank(message = "Customer ID is required")
	        @Size(max = 100, message = "Customer ID must be at most 100 characters")
	        String customerId,

	        @NotBlank(message = "Currency is required")
	        @Pattern(regexp = "[A-Z]{3}", message = "Currency must be a three-letter uppercase code")
	        String currency
		) {

}
