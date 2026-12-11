package com.einfochips.controller;

import java.net.URI;

import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.einfochips.dto.PaymentRequest;
import com.einfochips.dto.PaymentResponse;
import com.einfochips.filter.CorrelationIdFilter;
import com.einfochips.service.PaymentService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/payments")
@RequiredArgsConstructor
public class PaymentController {

	private final PaymentService payments;

	/** Accepts a payment and returns the URL for checking its status. */
	@PostMapping
	public ResponseEntity<PaymentResponse> create(
			@RequestHeader("Idempotency-Key") @NotBlank @Size(max = 120) String key,
			@Valid @RequestBody PaymentRequest request) {

		String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
		PaymentResponse payment = payments.create(key, request, correlationId);

		return ResponseEntity.accepted().location(URI.create("/payments/" + payment.paymentId())).body(payment);
	}

	/** Returns the latest saved status of a payment. */
	@GetMapping("/{id}")
	public PaymentResponse get(@PathVariable Long id) {
		return payments.get(id);
	}

}
