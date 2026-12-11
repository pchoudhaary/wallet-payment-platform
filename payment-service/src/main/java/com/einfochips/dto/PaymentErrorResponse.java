package com.einfochips.dto;

import java.util.List;

/** Shows what went wrong and gives an ID to find it in the logs. */
public record PaymentErrorResponse(
	        int status,
	        String message,
	        String correlationId,
	        List<String> violations) {

}
