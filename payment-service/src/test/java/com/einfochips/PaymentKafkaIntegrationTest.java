package com.einfochips;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import static org.awaitility.Awaitility.await;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.einfochips.dto.DebitWork;
import com.einfochips.dto.Outcome;
import com.einfochips.dto.PaymentRequest;
import com.einfochips.enums.PaymentStatus;
import com.einfochips.enums.State;
import com.einfochips.service.PaymentDebitTransactions;
import com.einfochips.service.PaymentService;

@SpringBootTest(properties = { "payment.kafka.enabled=true", "payment.saga.enabled=false",        "payment.kafka.topics.credit-requested=wallet.credit.request.test",
        "payment.kafka.topics.credit-result=wallet.credit.result.test",
        "payment.kafka.topics.credit-result-dlt=wallet.credit.result.test.dlq" })
@ActiveProfiles("test")
@Import(PaymentKafkaIntegrationTest.TestTopics.class)
class PaymentKafkaIntegrationTest {

	@Autowired
	private PaymentService payments;

	@Autowired
	private PaymentDebitTransactions debitTransactions;

	@Autowired
	private KafkaTemplate<String, String> kafka;

	@Autowired
	private JdbcTemplate jdbc;

	/** Repeated credit rejection results must stage one refund to the sender. */
	@Test
	void duplicateCreditRejectionQueuesOneRefundAndWaitsForConfirmation() throws Exception {

		assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).as("Integration test database")
				.isEqualTo("payment_test");

		Long paymentId = createPaymentWithConfirmedDebit();
		String creditOperation = "PAY-" + paymentId + "-CREDIT";
		String refundOperation = "PAY-" + paymentId + "-COMPENSATE";

		// Send an exact replay, then a new event for the same rejected operation.
		String rejection = result(paymentId, creditOperation, "REJECTED", "WALLET_NOT_FOUND");
		publishResult(paymentId, rejection);
		publishResult(paymentId, rejection);
		publishResult(paymentId, result(paymentId, creditOperation, "REJECTED", "WALLET_NOT_FOUND"));

		await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
			assertThat(payments.get(paymentId).status()).isEqualTo(PaymentStatus.COMPENSATION_PENDING);

			// The first and third events have different IDs. The exact replay adds no row.
			assertThat(count("""
					SELECT COUNT(*) FROM payment_inbox
					WHERE payment_id = ? AND operation_id = ?
					""", paymentId, creditOperation)).isEqualTo(2);

			assertThat(count("""
					SELECT COUNT(*) FROM payment_saga_steps
					WHERE payment_id = ? AND step_name = 'COMPENSATE'
					""", paymentId)).isEqualTo(1);

			assertThat(count("""
					SELECT COUNT(*) FROM payment_outbox
					WHERE aggregate_id = ?
					  AND topic = 'wallet.credit.request.test'
					  AND JSON_UNQUOTE(JSON_EXTRACT(payload, '$.operationId')) = ?
					""", paymentId, refundOperation)).isEqualTo(1);

			// Kafka acknowledged the refund command and its target is the original sender.
			assertThat(count("""
					SELECT COUNT(*) FROM payment_outbox
					WHERE aggregate_id = ?
					  AND topic = 'wallet.credit.request.test'
					  AND event_key = '101'
					  AND status = 'SENT'
					  AND JSON_UNQUOTE(JSON_EXTRACT(payload, '$.operationId')) = ?
					  AND JSON_UNQUOTE(JSON_EXTRACT(payload, '$.destinationWalletId')) = '101'
					""", paymentId, refundOperation)).isEqualTo(1);
		});

		publishResult(paymentId, result(paymentId, refundOperation, "SUCCEEDED", ""));

		await().atMost(Duration.ofSeconds(20))
				.untilAsserted(() -> assertThat(payments.get(paymentId).status()).isEqualTo(PaymentStatus.FAILED));
	}

	/** Records a confirmed debit through the real Payment transaction. */
	private Long createPaymentWithConfirmedDebit() {
		String key = "kafka-test-" + UUID.randomUUID();
		Long paymentId = payments.create(key, new PaymentRequest(101L, 202L, "300.0000", "INR"), key).paymentId();

		Long debitStepId = jdbc.queryForObject("""
				SELECT id FROM payment_saga_steps
				WHERE payment_id = ? AND step_name = 'DEBIT'
				""", Long.class, paymentId);

		DebitWork work = debitTransactions.claim(paymentId, debitStepId).orElseThrow();
		debitTransactions.complete(work, Optional.of(new Outcome(State.SUCCEEDED, null)));

		return paymentId;
	}

	private void publishResult(Long paymentId, String payload) throws Exception {
		kafka.send("wallet.credit.result.test", paymentId.toString(), payload).get(15, TimeUnit.SECONDS);
	}

	private static String result(Long paymentId, String operationId, String outcome, String reason) {
		return """
				{"eventId":"%s","schemaVersion":1,"paymentId":%d,
				 "operationId":"%s","result":"%s","reason":"%s"}
				""".formatted(UUID.randomUUID(), paymentId, operationId, outcome, reason);
	}

	private long count(String sql, Object... args) {
		return jdbc.queryForObject(sql, Long.class, args);
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class TestTopics {

		/** Provides the topics needed when Wallet Service is stopped. */
		@Bean
		KafkaAdmin.NewTopics paymentTestTopics() {
			return new KafkaAdmin.NewTopics(
					TopicBuilder.name("wallet.credit.request.test").partitions(1).replicas(1).build(),
					TopicBuilder.name("wallet.credit.result.test").partitions(1).replicas(1).build());
		}
	}

}
