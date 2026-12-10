package com.einfochips.messaging;

import java.time.LocalDateTime;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.einfochips.entity.WalletOutboxEntity;
import com.einfochips.repository.WalletOutboxRepository;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "wallet.kafka.enabled", havingValue = "true")
public class WalletOutboxPublisher {

	private final WalletOutboxRepository outbox;
	private final KafkaTemplate<Object, Object> kafkaTemplate;

	// Reads one pending row, sends it outside the database transaction, then saves
	// the result.
	@Scheduled(fixedDelay = 500)
	public void publishNext() {
		WalletOutboxEntity event = outbox.findFirstByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAscIdAsc(
				"PENDING", LocalDateTime.now()).orElse(null);

		if (event == null) {
			return;
		}

		try {
			kafkaTemplate.send(event.getTopic(), event.getEventKey(), event.getPayload()).get(35, TimeUnit.SECONDS);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			return;
		} catch (ExecutionException | TimeoutException | RuntimeException exception) {
			long delay = Math.min(60L, 2L * (event.getAttempts() + 1L)) + ThreadLocalRandom.current().nextInt(3);

			event.retryAt(LocalDateTime.now().plusSeconds(delay));
			outbox.save(event);
			return;
		}

		event.markSent();
		outbox.save(event);
	}

}
