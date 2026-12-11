package com.einfochips.dto;

import java.util.UUID;

import com.einfochips.enums.WalletCreditResultStatus;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Tells Payment whether the credit or refund succeeded. */
public record CreditResult(

		@NotNull UUID eventId, @NotNull Integer schemaVersion, @NotNull @Positive Long paymentId,
		@NotBlank @Size(max = 120) String operationId, @NotNull WalletCreditResultStatus result,
		@Size(max = 60) String reason

) {

}
