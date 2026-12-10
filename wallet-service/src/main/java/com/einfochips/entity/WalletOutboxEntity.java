package com.einfochips.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "wallet_outbox")
@Getter
@NoArgsConstructor
public class WalletOutboxEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "event_id", nullable = false, columnDefinition = "CHAR(36)")
	private String eventId;

	@Column(nullable = false, length = 120)
	private String topic;

	@Column(name = "event_key", nullable = false, length = 120)
	private String eventKey;

	@Column(nullable = false, columnDefinition = "JSON")
	private String payload;

	@Column(nullable = false, length = 20)
	private String status;

	@Column(nullable = false)
	private int attempts;

	@Column(name = "next_attempt_at", nullable = false)
	private LocalDateTime nextAttemptAt;

	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	// Queues the result for Kafka when the credit transaction commits.
	public WalletOutboxEntity(String eventId, String eventKey, String payload, LocalDateTime now) {
		this.eventId = eventId;
		this.topic = "wallet.credit.result";
		this.eventKey = eventKey;
		this.payload = payload;
		this.status = "PENDING";
		this.nextAttemptAt = now;
		this.createdAt = now;
	}

	// Marks the result sent after Kafka acknowledges it.
	public void markSent() {
		this.status = "SENT";
	}

	// Leaves the result pending and gives it a later retry time.
	public void retryAt(LocalDateTime nextAttemptAt) {
		this.attempts++;
		this.nextAttemptAt = nextAttemptAt;
	}

}
