package com.einfochips.service;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import com.einfochips.dto.Message;
import com.einfochips.entity.PaymentOutbox;
import com.einfochips.enums.PaymentOutboxStatus;
import com.einfochips.repo.PaymentOutboxRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PaymentOutboxTransactions {

	private final PaymentOutboxRepository outbox;

	/** Claims a due event and commits the lease before the Kafka send. */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public Optional<Message> claim(String eventId) {
		PaymentOutbox event = outbox.findOneByEventId(eventId).orElse(null);
		LocalDateTime now = LocalDateTime.now();

		if (event == null || event.getStatus() != PaymentOutboxStatus.PENDING || event.getNextAttemptAt().isAfter(now)
				|| (event.getLockedUntil() != null && event.getLockedUntil().isAfter(now))) {
			return Optional.empty();
		}

		event.claimUntil(now.plusSeconds(60));

		return Optional.of(new Message(event.getEventId(), event.getTopic(), event.getEventKey(), event.getPayload(),
				event.getAttempts()));
	}

	/** Saves the result only if this attempt still owns the event. */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public void complete(Message message, boolean acknowledged) {
		PaymentOutbox event = outbox.findOneByEventId(message.eventId()).orElseThrow();
		LocalDateTime now = LocalDateTime.now();

		// Only the current send attempt can update the message.
		if (event.getStatus() != PaymentOutboxStatus.PENDING || event.getAttempts() != message.attempt()
				|| event.getLockedUntil() == null || !event.getLockedUntil().isAfter(now)) {
			return;
		}

		if (acknowledged) {
			event.markSent();
			return;
		}

		// Add a small random wait so failed messages do not all retry together.
		long delaySeconds = Math.min(60L, 1L << Math.min(message.attempt(), 6));
		long jitterMillis = ThreadLocalRandom.current().nextLong(500);

		event.retryAt(now.plusSeconds(delaySeconds).plusNanos(jitterMillis * 1_000_000L));
	}

}
