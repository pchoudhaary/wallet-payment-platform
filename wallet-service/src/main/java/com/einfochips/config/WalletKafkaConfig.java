package com.einfochips.config;

import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.einfochips.exception.WalletException;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "wallet.kafka.enabled", havingValue = "true")
public class WalletKafkaConfig {

	// Creates the topics for local testing with one broker.
	@Bean
	KafkaAdmin.NewTopics walletTopics() {
		return new KafkaAdmin.NewTopics(TopicBuilder.name("wallet.credit.requested").partitions(1).replicas(1).build(),
				TopicBuilder.name("wallet.credit.result").partitions(1).replicas(1).build(),
				TopicBuilder.name("wallet.credit.requested.dlt").partitions(1).replicas(1).build());
	}

	// Retries temporary failures and checks that dead-letter publication succeeded.
	@Bean
	DefaultErrorHandler walletKafkaErrorHandler(KafkaTemplate<Object, Object> template) {
		DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(template,
				(record, failure) -> new TopicPartition("wallet.credit.requested.dlt", -1));
		recoverer.setFailIfSendResultIsError(true);

		ExponentialBackOffWithMaxRetries backoff = new ExponentialBackOffWithMaxRetries(3);
		backoff.setInitialInterval(500);
		backoff.setMultiplier(2.0);
		backoff.setMaxInterval(2000);

		DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backoff);
		handler.addNotRetryableExceptions(IllegalArgumentException.class, WalletException.class);
		return handler;
	}

}
