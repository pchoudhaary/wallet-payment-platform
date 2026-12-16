package com.einfochips.service;

import java.time.LocalDateTime;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import com.einfochips.client.WalletClient;
import com.einfochips.dto.LookUpWork;
import com.einfochips.dto.Outcome;
import com.einfochips.enums.PaymentStepName;
import com.einfochips.enums.PaymentStepState;
import com.einfochips.repo.PaymentSagaStepRepository;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "payment.saga", name = "enabled", havingValue = "true")
public class PaymentCreditReconciliationWorker {

	private final PaymentSagaStepRepository steps;
	private final PaymentCreditResultService results;
	private final WalletClient wallet;

	/** Checks at most one destination credit and one refund per poll. */
	@Scheduled(fixedDelayString = "${payment.saga.reconciliation-poll-ms:5000}")
	public void reconcile() {
		checkNext(PaymentStepName.CREDIT);
		checkNext(PaymentStepName.COMPENSATE);
	}

	private void checkNext(PaymentStepName stepName) {
		// Set the next check time so another worker waits.
		steps.findFirstByStepNameAndStateAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAscIdAsc(stepName,
				PaymentStepState.PENDING, LocalDateTime.now())
				.flatMap(step -> results.reserveLookup(step.getPaymentId(), step.getOperationId()))
				.ifPresent(this::lookup);
	}

	/** Calls Wallet after the reservation transaction has committed. */
	private void lookup(LookUpWork work) {
		Outcome outcome;
		try {
			outcome = wallet.lookup(work.operationId(), work.correlationId());
		} catch (RestClientException | CallNotPermittedException failure) {
			// reserveLookup() already scheduled the next attempt.
			return;
		}

		results.acceptLookup(work, outcome);
	}

}
