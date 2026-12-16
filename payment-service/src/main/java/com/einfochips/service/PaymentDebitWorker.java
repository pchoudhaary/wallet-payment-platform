package com.einfochips.service;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import com.einfochips.client.WalletClient;
import com.einfochips.dto.DebitWork;
import com.einfochips.dto.Outcome;
import com.einfochips.enums.PaymentStepName;
import com.einfochips.enums.PaymentStepState;
import com.einfochips.enums.State;
import com.einfochips.repo.PaymentSagaStepRepository;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "payment.saga", name = "enabled", havingValue = "true")
public class PaymentDebitWorker {

	private final PaymentDebitTransactions transactions;
	private final WalletClient wallet;
	private final PaymentSagaStepRepository steps;

	/** Finds one due debit, claims it, then calls Wallet after the claim commits. */
	@Scheduled(fixedDelayString = "${payment.saga.poll-ms:1000}")
	public void run() {
	    steps.findFirstByStepNameAndStateAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAscIdAsc(
	                    PaymentStepName.DEBIT, PaymentStepState.PENDING, LocalDateTime.now())
	            .flatMap(step -> transactions.claim(step.getPaymentId(), step.getId()))
	            .ifPresent(work -> {
	                Optional<Outcome> result = callWallet(work);
	                transactions.complete(work, result);
	            });
	}
	/**
	 * Looks up earlier attempts before repeating the debit with its original ID.
	 */
	private Optional<Outcome> callWallet(DebitWork work) {
		try {
			// Wallet may have taken the money even if Payment got no reply.
			if (work.attempts() > 1) {
				Outcome saved = wallet.lookup(work.request().operationId(), work.correlationId());

				if (saved.state() != State.NOT_FOUND) {
					return Optional.of(saved);
				}
			}

			return Optional.of(wallet.debit(work.walletId(), work.request(), work.correlationId()));
		} catch (RestClientException | CallNotPermittedException failure) {
			return Optional.empty();
		}
	}

}
