package com.einfochips.exception;

import java.util.List;

import org.slf4j.MDC;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import com.einfochips.dto.PaymentErrorResponse;
import com.einfochips.filter.CorrelationIdFilter;

@RestControllerAdvice
public class PaymentExceptionHandler {

	/** Returns errors raised by PaymentService, such as 404 and 409. */
	@ExceptionHandler(ResponseStatusException.class)
	public ResponseEntity<PaymentErrorResponse> handlePaymentError(ResponseStatusException exception) {
		return ResponseEntity.status(exception.getStatusCode()).headers(exception.getHeaders())
				.body(errorBody(exception.getStatusCode(), exception.getReason(), List.of()));
	}

	/**
	 * Returns validation messages when Spring validates the request body
	 * independently.
	 */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<PaymentErrorResponse> handleInvalidBody(MethodArgumentNotValidException exception) {
		List<String> violations = exception.getBindingResult().getAllErrors().stream()
				.map(MessageSourceResolvable::getDefaultMessage).toList();

		return badRequest("Payment request validation failed", violations);
	}

	/**
	 * Returns validation messages when Spring validates controller parameters
	 * together.
	 */
	@ExceptionHandler(HandlerMethodValidationException.class)
	public ResponseEntity<PaymentErrorResponse> handleInvalidParameters(HandlerMethodValidationException exception) {
		if (exception.isForReturnValue()) {
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
					.body(errorBody(HttpStatus.INTERNAL_SERVER_ERROR, "Payment response validation failed", List.of()));
		}

		List<String> violations = exception.getParameterValidationResults().stream()
				.flatMap(result -> result.getResolvableErrors().stream())
				.map(MessageSourceResolvable::getDefaultMessage).toList();

		return badRequest("Payment request validation failed", violations);
	}

	/** Returns a clear message when a required header is missing. */
	@ExceptionHandler(MissingRequestHeaderException.class)
	public ResponseEntity<PaymentErrorResponse> handleMissingHeader(MissingRequestHeaderException exception) {
		return badRequest("Required header is missing: " + exception.getHeaderName(), List.of());
	}

	/** Handles missing request body. */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<PaymentErrorResponse> handleUnreadableBody() {
		return badRequest("Request body must contain valid payment JSON", List.of());
	}

	/** Handles values Spring cannot convert, such as GET /payments/abc. */
	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public ResponseEntity<PaymentErrorResponse> handleInvalidParameter(MethodArgumentTypeMismatchException exception) {
		return badRequest("Payment ID must be a valid number", List.of());
	}

	/** Builds a 400 response for an invalid request. */
	private ResponseEntity<PaymentErrorResponse> badRequest(String message, List<String> violations) {
		return ResponseEntity.badRequest().body(errorBody(HttpStatus.BAD_REQUEST, message, violations));
	}

	/** Uses the same correlation ID that the filter puts in the response header. */
	private PaymentErrorResponse errorBody(HttpStatusCode status, String message, List<String> violations) {
		return new PaymentErrorResponse(status.value(), message, MDC.get(CorrelationIdFilter.MDC_KEY), violations);
	}

}
