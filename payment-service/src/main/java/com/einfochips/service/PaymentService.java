package com.einfochips.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.einfochips.audit.AuditLog;
import com.einfochips.dto.PaymentRequest;
import com.einfochips.dto.PaymentResponse;
import com.einfochips.entity.Payment;
import com.einfochips.repo.PaymentRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PaymentService {

	private final PaymentRepository payments;
	private final PaymentWriter writer;

	/** Creates a payment or returns the saved payment for the same request. */
	@AuditLog("PAYMENT_ACCEPT")
	public PaymentResponse create(String key, PaymentRequest request, String correlationId) {
		// Treat 300 and 300.0000 as the same amount.
		BigDecimal amount = new BigDecimal(request.amount()).setScale(4);
		String hash = requestHash(request, amount);

		// Check if this payment request was already saved.
		Payment existing = payments.findByIdempotencyKey(key).orElse(null);
		if (existing != null) {
			return replay(existing, hash);
		}

		try {
			return writer.insert(key, hash, request, amount, correlationId);
		} catch (DataIntegrityViolationException failure) {
			// The write has rolled back. Another request may have committed this key.
			Payment winner = payments.findByIdempotencyKey(key).orElseThrow(() -> failure);
			return replay(winner, hash);
		}
	}

	/** Reads a payment by its primary key. */
	public PaymentResponse get(Long id) {
		return payments.findById(id).map(PaymentService::toResponse)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
	}

	/** Rejects the same idempotency key when the payment details have changed. */
	private static PaymentResponse replay(Payment payment, String hash) {
		if (!payment.getRequestHash().equals(hash)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Idempotency-Key already used for a different payment");
		}
		return toResponse(payment);
	}

	private static PaymentResponse toResponse(Payment payment) {
		return new PaymentResponse(payment.getId(), payment.getStatus(), payment.getFailureCode());
	}

	/** Hashes the request so 300 and 300.0000 match. */
	private static String requestHash(PaymentRequest request, BigDecimal amount) {
		String canonical = "v1|" + request.sourceWalletId() + "|" + request.destinationWalletId() + "|"
				+ request.currency() + "|" + amount.toPlainString();

		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException failure) {
			throw new IllegalStateException("SHA-256 is unavailable", failure);
		}
	}
}
