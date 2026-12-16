package com.einfochips.kafka;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;

@Configuration
@ConditionalOnProperty(prefix = "payment.kafka", name = "enabled", havingValue = "true")
public class PaymentKafkaResultConfig {

	/** Creates Payment's result DLQ for the local single-broker setup. */
	@Bean
	NewTopic paymentCreditResultDlq(@Value("${payment.kafka.topics.credit-result-dlt}") String topic) {
		return TopicBuilder.name(topic).partitions(1).replicas(1).build();
	}

	/**
	 * Retries temporary failures and publishes unprocessable results to the DLQ.
	 */
	@Bean
	DefaultErrorHandler paymentKafkaErrorHandler(KafkaTemplate<String, String> kafka,
			@Value("${payment.kafka.topics.credit-result-dlt}") String dlqTopic) {
		DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafka,
				(record, failure) -> new TopicPartition(dlqTopic, -1));
		recoverer.setFailIfSendResultIsError(true);

		ExponentialBackOffWithMaxRetries retry = new ExponentialBackOffWithMaxRetries(3);
		retry.setInitialInterval(500);
		retry.setMultiplier(2);
		retry.setMaxInterval(2_000);

		DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, retry);
		handler.addNotRetryableExceptions(IllegalArgumentException.class);
		return handler;
	}

}
