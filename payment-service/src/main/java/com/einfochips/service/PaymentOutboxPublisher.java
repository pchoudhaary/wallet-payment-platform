package com.einfochips.service;

import java.time.LocalDateTime;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.common.KafkaException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import com.einfochips.dto.Message;
import com.einfochips.entity.PaymentOutbox;
import com.einfochips.enums.PaymentOutboxStatus;
import com.einfochips.repo.PaymentOutboxRepository;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "payment.kafka", name = "enabled", havingValue = "true")
public class PaymentOutboxPublisher {

	private final PaymentOutboxRepository outbox;
	private final PaymentOutboxTransactions transactions;
	private final KafkaTemplate<String, String> kafka;

	/**
	 * Finds one event, claims it in MySQL, then sends it outside the transaction.
	 */
	@Scheduled(fixedDelayString = "${payment.outbox.poll-ms:1000}")
	public void publish() {
		outbox.findFirstByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAscEventIdAsc(
				PaymentOutboxStatus.PENDING, LocalDateTime.now()).map(PaymentOutbox::getEventId)
				.flatMap(transactions::claim).ifPresent(this::send);
	}

	/** Waits for Kafka acknowledgment before recording a successful send. */
	private void send(Message message) {
		boolean acknowledged;

		try {
			kafka.send(message.topic(), message.key(), message.payload()).get(35, TimeUnit.SECONDS);
			acknowledged = true;
		} catch (InterruptedException failure) {
			// Keep the claim so the next worker can retry after it expires.
			Thread.currentThread().interrupt();
			return;
		} catch (ExecutionException | TimeoutException | KafkaException failure) {
			acknowledged = false;
		}

		transactions.complete(message, acknowledged);
	}

}
