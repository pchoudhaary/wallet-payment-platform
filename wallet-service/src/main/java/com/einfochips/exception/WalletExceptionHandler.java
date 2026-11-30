package com.einfochips.exception;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.einfochips.enums.WalletErrorCode;
import com.einfochips.exception.WalletErrorResponse.FieldViolation;
import com.einfochips.filter.CorrelationIdFilter;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;

@RestControllerAdvice
@RequiredArgsConstructor
public class WalletExceptionHandler {

	private final HttpServletRequest request;

	@ExceptionHandler(WalletException.class)
	public ResponseEntity<WalletErrorResponse> handleWalletException(WalletException exception) {

		WalletErrorCode code = exception.getCode();

		HttpStatus status = switch (code) {
		case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
		case WALLET_NOT_FOUND, OPERATION_NOT_FOUND -> HttpStatus.NOT_FOUND;
		case WALLET_ALREADY_EXISTS, IDEMPOTENCY_CONFLICT, WALLET_INACTIVE, CURRENCY_MISMATCH, INSUFFICIENT_FUNDS,
				BALANCE_LIMIT_EXCEEDED ->
			HttpStatus.CONFLICT;
		};

		return error(status, code, exception.getMessage(), List.of());
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<WalletErrorResponse> handleInvalidBody(MethodArgumentNotValidException exception) {
		List<FieldViolation> violations = exception.getBindingResult().getFieldErrors().stream()
				.map(field -> new FieldViolation(field.getField(), field.getDefaultMessage())).toList();

		return error(HttpStatus.BAD_REQUEST, WalletErrorCode.INVALID_REQUEST, "Request validation failed", violations);
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<WalletErrorResponse> handleUnreadableBody() {
		return error(HttpStatus.BAD_REQUEST, WalletErrorCode.INVALID_REQUEST,
				"Request body is missing or could not be read", List.of());
	}

	@ExceptionHandler({ MissingRequestHeaderException.class, MethodArgumentTypeMismatchException.class })
	public ResponseEntity<WalletErrorResponse> handleInvalidRequestArgument() {
		return error(HttpStatus.BAD_REQUEST, WalletErrorCode.INVALID_REQUEST,
				"A required request header is missing or a request argument is invalid", List.of());
	}

	@ExceptionHandler(HandlerMethodValidationException.class)
	public ResponseEntity<WalletErrorResponse> handleMethodValidation(HandlerMethodValidationException exception) {
		if (exception.isForReturnValue()) {
			return ResponseEntity.internalServerError().build();
		}

		List<FieldViolation> violations = new ArrayList<>();

		for (ParameterErrors bodyResult : exception.getBeanResults()) {
			for (FieldError fieldError : bodyResult.getFieldErrors()) {
				violations.add(new FieldViolation(fieldError.getField(), fieldError.getDefaultMessage()));
			}
		}

		for (ParameterValidationResult parameterResult : exception.getValueResults()) {
			MethodParameter parameter = parameterResult.getMethodParameter();
			RequestHeader header = parameter.getParameterAnnotation(RequestHeader.class);
			String field = header != null ? header.value() : parameter.getParameterName();

			for (MessageSourceResolvable validationError : parameterResult.getResolvableErrors()) {
				violations.add(
						new FieldViolation(field != null ? field : "request", validationError.getDefaultMessage()));
			}
		}
		return error(HttpStatus.BAD_REQUEST, WalletErrorCode.INVALID_REQUEST, "Request validation failed", violations);
	}

	private ResponseEntity<WalletErrorResponse> error(HttpStatus status, WalletErrorCode code, String message,
			List<FieldViolation> violations) {
		String correlationId = (String) request.getAttribute(CorrelationIdFilter.REQUEST_ATTRIBUTE);

		if (correlationId == null) {
			correlationId = UUID.randomUUID().toString();
		}

		return ResponseEntity.status(status).header(CorrelationIdFilter.HEADER_NAME, correlationId)
				.body(new WalletErrorResponse(code, message, correlationId, violations));
	}

}
