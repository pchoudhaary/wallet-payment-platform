package com.einfochips.service;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import com.einfochips.audit.AuditLog;
import com.einfochips.dto.CreditCommand;
import com.einfochips.dto.CreditResult;
import com.einfochips.dto.LookUpWork;
import com.einfochips.dto.Outcome;
import com.einfochips.entity.Payment;
import com.einfochips.entity.PaymentInbox;
import com.einfochips.entity.PaymentOutbox;
import com.einfochips.entity.PaymentSagaStep;
import com.einfochips.enums.PaymentStatus;
import com.einfochips.enums.PaymentStepName;
import com.einfochips.enums.PaymentStepState;
import com.einfochips.enums.State;
import com.einfochips.enums.WalletCreditResultStatus;
import com.einfochips.repo.PaymentInboxReposistory;
import com.einfochips.repo.PaymentOutboxRepository;
import com.einfochips.repo.PaymentRepository;
import com.einfochips.repo.PaymentSagaStepRepository;
import tools.jackson.databind.ObjectMapper;

@Service
public class PaymentCreditResultService {

	private final PaymentRepository payments;
	private final PaymentSagaStepRepository steps;
	private final PaymentInboxReposistory inbox;
	private final PaymentOutboxRepository outbox;
	private final ObjectMapper json;
	private final String creditTopic;

	public PaymentCreditResultService(PaymentRepository payments, PaymentSagaStepRepository steps,
			PaymentInboxReposistory inbox, PaymentOutboxRepository outbox, ObjectMapper json,
			@Value("${payment.kafka.topics.credit-requested}") String creditTopic) {
		this.payments = payments;
		this.steps = steps;
		this.inbox = inbox;
		this.outbox = outbox;
		this.json = json;
		this.creditTopic = creditTopic;
	}

	/** Saves the inbox entry, Saga changes, and any refund command together. */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	@AuditLog("PAYMENT_CREDIT_RESULT")
	public void accept(CreditResult result) {
		Payment payment = payments.findOneById(result.paymentId())
				.orElseThrow(() -> new IllegalArgumentException("Unknown payment ID"));

		String eventId = result.eventId().toString();
		PaymentInbox previous = inbox.findByEventId(eventId).orElse(null);

		// If this Kafka message was already handled, skip it.
		if (previous != null) {
			if (!previous.getPaymentId().equals(result.paymentId())
					|| !previous.getOperationId().equals(result.operationId())
					|| previous.getResult() != result.result()) {
				throw new IllegalArgumentException("Kafka event ID was reused");
			}
			return;
		}

		PaymentSagaStep step = steps.findByPaymentIdAndOperationId(payment.getId(), result.operationId())
				.orElseThrow(() -> new IllegalArgumentException("Unknown Wallet operation"));

		if (step.getStepName() == PaymentStepName.DEBIT) {
			throw new IllegalArgumentException("Debit does not accept Kafka credit results");
		}

		LocalDateTime now = LocalDateTime.now();
		PaymentStepState finalState = result.result() == WalletCreditResultStatus.SUCCEEDED ? PaymentStepState.SUCCEEDED
				: PaymentStepState.REJECTED;

		// The worker may have already checked this step with Wallet.
		if (step.getState() == PaymentStepState.PENDING) {
			applyResult(payment, step, finalState, result.reason(), now);
		} else if (step.getState() != finalState) {
			throw new IllegalArgumentException("Wallet returned a conflicting result");
		}

		inbox.save(new PaymentInbox(eventId, result.operationId(), payment.getId(), result.result(), now));

	}

	/** Queues a credit to the original sender using a separate compensation ID. */
	private void queueRefund(Payment payment, LocalDateTime now) {
		PaymentSagaStep refund = steps
				.save(new PaymentSagaStep(payment.getId(), PaymentStepName.COMPENSATE, now.plusSeconds(60), now));

		String eventId = UUID.randomUUID().toString();
		String correlationId = payment.getCorrelationId() == null ? "payment-" + payment.getId()
				: payment.getCorrelationId();

		// Send the refund back to the original sender. Use that wallet ID as the Kafka key.
		CreditCommand command = new CreditCommand(eventId, 1, payment.getId(), refund.getOperationId(),
				payment.getDestinationWalletId(), payment.getSourceWalletId(), payment.getAmount().toPlainString(),
				payment.getCurrency(), OffsetDateTime.now(ZoneId.of("Asia/Kolkata")).toString(), correlationId,payment.getRequestHash());

		outbox.save(new PaymentOutbox(eventId, payment.getId(), creditTopic, payment.getSourceWalletId().toString(),
				json.writeValueAsString(command), now));
	}

	/** Reserves the next lookup time before the worker calls Wallet. */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public Optional<LookUpWork> reserveLookup(Long paymentId, String operationId) {
		Payment payment = payments.findOneById(paymentId).orElseThrow();
		PaymentSagaStep step = steps.findByPaymentIdAndOperationId(paymentId, operationId).orElseThrow();

		LocalDateTime now = LocalDateTime.now();

		if (step.getStepName() == PaymentStepName.DEBIT || step.getState() != PaymentStepState.PENDING
				|| step.getNextAttemptAt() == null || step.getNextAttemptAt().isAfter(now)) {
			return Optional.empty();
		}

		// Also sets the retry time if Wallet is unavailable or this worker stops.
		step.retryAt(now.plusSeconds(30), now);

		if (step.getStepName() == PaymentStepName.CREDIT && payment.getStatus() == PaymentStatus.CREDIT_PENDING) {
			payment.updateStatus(PaymentStatus.CREDIT_RECONCILING, null, now);
		}

		String correlationId = payment.getCorrelationId() == null ? "payment-" + paymentId : payment.getCorrelationId();

		return Optional.of(new LookUpWork(paymentId, operationId, correlationId));
	}

	/**
	 * Applies a saved Wallet outcome if Kafka has not already resolved the step.
	 */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public void acceptLookup(LookUpWork work, Outcome outcome) {
		// If Wallet has no record, leave the step pending and check again later.
		if (outcome.state() == State.NOT_FOUND) {
			return;
		}

		Payment payment = payments.findOneById(work.paymentId()).orElseThrow();
		PaymentSagaStep step = steps.findByPaymentIdAndOperationId(work.paymentId(), work.operationId()).orElseThrow();

		if (step.getStepName() == PaymentStepName.DEBIT || step.getState() != PaymentStepState.PENDING) {
			return;
		}

		PaymentStepState finalState = outcome.state() == State.SUCCEEDED ? PaymentStepState.SUCCEEDED
				: PaymentStepState.REJECTED;

		applyResult(payment, step, finalState, outcome.reason(), LocalDateTime.now());
	}

	/** Applies the same business transition for a Kafka result or a REST lookup. */
	private void applyResult(Payment payment, PaymentSagaStep step, PaymentStepState finalState, String reason,
			LocalDateTime now) {
		step.finish(finalState, now);
		boolean succeeded = finalState == PaymentStepState.SUCCEEDED;

		if (step.getStepName() == PaymentStepName.CREDIT) {
			if (succeeded) {
				payment.updateStatus(PaymentStatus.COMPLETED, null, now);
			} else {
				payment.updateStatus(PaymentStatus.COMPENSATION_PENDING, reasonOrDefault(reason, "CREDIT_REJECTED"),
						now);
				queueRefund(payment, now);
			}
			return;
		}

		if (succeeded) {
			payment.updateStatus(PaymentStatus.FAILED, payment.getFailureCode(), now);
		} else {
			payment.updateStatus(PaymentStatus.COMPENSATION_PENDING, reasonOrDefault(reason, "REFUND_REJECTED"), now);
		}

	}

	private static String reasonOrDefault(String reason, String defaultReason) {
		return reason == null || reason.isBlank() || reason.length() > 60 ? defaultReason : reason;
	}
}
