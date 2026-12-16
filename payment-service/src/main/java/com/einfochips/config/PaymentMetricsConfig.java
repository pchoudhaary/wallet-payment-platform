package com.einfochips.config;

import java.time.Duration;
import java.time.LocalDateTime;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.einfochips.enums.PaymentOutboxStatus;
import com.einfochips.enums.PaymentStatus;
import com.einfochips.repo.PaymentOutboxRepository;
import com.einfochips.repo.PaymentRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;

@Configuration(proxyBeanMethods = false)
public class PaymentMetricsConfig {

	/** Registers gauges for pending Kafka events and unresolved refunds. */
	@Bean
	MeterBinder paymentBacklogMetrics(PaymentOutboxRepository outbox, PaymentRepository payments) {
		return registry -> {
			Gauge.builder("payment.outbox.pending", outbox, repo -> repo.countByStatus(PaymentOutboxStatus.PENDING))
					.description("Payment events awaiting Kafka acknowledgment").register(registry);

			Gauge.builder("payment.outbox.oldest.age.seconds", outbox, repo -> oldestPendingAgeSeconds(repo))
					.description("Age of the oldest pending Payment outbox event").baseUnit("seconds")
					.register(registry);

			Gauge.builder("payment.compensation.pending", payments,
					repo -> repo.countByStatus(PaymentStatus.COMPENSATION_PENDING))
					.description("Payments waiting for confirmed compensation").register(registry);
		};
	}

	/** Uses the same time as the outbox writer. */
	private long oldestPendingAgeSeconds(PaymentOutboxRepository outbox) {
		return outbox.findFirstByStatusOrderByCreatedAtAscEventIdAsc(PaymentOutboxStatus.PENDING)
				.map(event -> Duration.between(event.getCreatedAt(), LocalDateTime.now()).toSeconds())
				.map(age -> Math.max(0L, age)).orElse(0L);
	}

}
