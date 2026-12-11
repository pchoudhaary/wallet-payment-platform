package com.einfochips.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.einfochips.dto.PaymentRequest;
import com.einfochips.dto.PaymentResponse;
import com.einfochips.entity.Payment;
import com.einfochips.entity.PaymentSagaStep;
import com.einfochips.enums.PaymentStepName;
import com.einfochips.repo.PaymentRepository;
import com.einfochips.repo.PaymentSagaStepRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PaymentWriter {

	private final PaymentRepository payments;
	private final PaymentSagaStepRepository sagaSteps;
	
	/** Saves the new payment and its first debit step in one transaction. */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public PaymentResponse insert(String key, String hash, PaymentRequest request, BigDecimal amount,
			String correlationId) {
		LocalDateTime now = LocalDateTime.now();

		Payment payment = payments.save(new Payment(key, hash, request.sourceWalletId(), request.destinationWalletId(),
				request.currency(), amount, correlationId, now));

		// Save the payment and debit step together so both survive a restart.
		Long paymentId = payment.getId();
		sagaSteps.save(new PaymentSagaStep(paymentId, PaymentStepName.DEBIT, now, now));

		return new PaymentResponse(paymentId, payment.getStatus(), null);
	}

}
