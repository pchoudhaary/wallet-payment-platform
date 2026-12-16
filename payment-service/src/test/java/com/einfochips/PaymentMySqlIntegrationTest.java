package com.einfochips;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.einfochips.dto.PaymentRequest;
import com.einfochips.service.PaymentService;

@SpringBootTest(properties = { "payment.saga.enabled=false", "payment.kafka.enabled=false",
		"spring.kafka.bootstrap-servers=localhost:9092" })
@ActiveProfiles("test")
public class PaymentMySqlIntegrationTest {

	@Autowired
	private PaymentService payments;

	@Autowired
	private JdbcTemplate jdbc;

	/** A failed debit step insert must roll back the payment saved before it. */
	@Test
	void rollsBackPaymentWhenDebitStepInsertFails() {

		// Confirm we are using the test database before creating a trigger.
		String database = jdbc.queryForObject("SELECT DATABASE()", String.class);
		assertThat(database).as("Integration test database").isEqualTo("payment_test");

		// Save the starting count so we can check that no debit step was added.
		long stepsBefore = count("SELECT COUNT(*) FROM payment_saga_steps");

		String key = "rollback-" + UUID.randomUUID();
		PaymentRequest request = new PaymentRequest(101L, 202L, "300.0000", "INR");

		// PaymentWriter saves the payment first. This trigger makes the next
		// write, the debit step insert, fail inside the same transaction
		jdbc.execute("""
				CREATE TRIGGER test_reject_payment_saga_step_insert
				BEFORE INSERT ON payment_saga_steps
				FOR EACH ROW
				SIGNAL SQLSTATE '45000'
				    SET MESSAGE_TEXT = 'Forced payment saga step insert failure'
				""");

		try {
			assertThatThrownBy(() -> payments.create(key, request, key))
					.hasStackTraceContaining("Forced payment saga step insert failure");

			// The service transaction has ended. The earlier payment insert
			// should have rolled back when the debit step insert failed.
			assertThat(count("SELECT COUNT(*) FROM payments WHERE idempotency_key = ?", key))
					.as("Payment row must roll back").isZero();

			assertThat(count("SELECT COUNT(*) FROM payment_saga_steps")).as("Saga step count must remain unchanged")
					.isEqualTo(stepsBefore);
		} finally {
			// Remove the trigger even if an assertion fails so later tests can insert steps
			jdbc.execute("DROP TRIGGER test_reject_payment_saga_step_insert");
		}
	}

	private long count(String sql, Object... arguments) {
		return jdbc.queryForObject(sql, Long.class, arguments);
	}

}
