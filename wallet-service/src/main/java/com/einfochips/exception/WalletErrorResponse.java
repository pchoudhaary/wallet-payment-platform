package com.einfochips.exception;

import java.util.List;

import com.einfochips.enums.WalletErrorCode;

public record WalletErrorResponse(WalletErrorCode code, String message, String correlationId,
		List<FieldViolation> violations) {

	public record FieldViolation(String field, String message) {
	}

}
