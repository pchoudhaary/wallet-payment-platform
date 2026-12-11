package com.einfochips.entity;

import java.time.LocalDateTime;

import com.einfochips.enums.PaymentOutboxStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "payment_outbox")
public class PaymentOutbox {

	@Id
	@Column(nullable = false, columnDefinition = "CHAR(36)")
	private String eventId;

	@Column(nullable = false)
	private Long aggregateId;

	@Column(nullable = false, length = 120)
	private String topic;

	@Column(nullable = false, length = 120)
	private String eventKey;

	@Column(name = "payload", nullable = false, columnDefinition = "JSON")
	private String payload;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private PaymentOutboxStatus status;

	@Column(nullable = false)
	private int attempts;

	@Column(nullable = false)
	private LocalDateTime nextAttemptAt;

	private LocalDateTime lockedUntil;

	@Column(nullable = false)
	private LocalDateTime createdAt;

	/** Stores the exact Kafka message for the publisher to send after commit. */
	public PaymentOutbox(String eventId, Long paymentId, String topic, String eventKey, String payload,
			LocalDateTime now) {
		this.eventId = eventId;
		this.aggregateId = paymentId;
		this.topic = topic;
		this.eventKey = eventKey;
		this.payload = payload;
		this.status = PaymentOutboxStatus.PENDING;
		this.nextAttemptAt = now;
		this.createdAt = now;
	}

	/** Reserves the event and makes it eligible again if the worker stops. */
	public void claimUntil(LocalDateTime leaseUntil) {
		this.lockedUntil = leaseUntil;
		this.nextAttemptAt = leaseUntil;
		this.attempts++;
	}

	/** Records that Kafka acknowledged the message. */
	public void markSent() {
		this.status = PaymentOutboxStatus.SENT;
		this.lockedUntil = null;
	}

	/** Releases the lease and sets the next send time. */
	public void retryAt(LocalDateTime nextAttemptAt) {
		this.lockedUntil = null;
		this.nextAttemptAt = nextAttemptAt;
	}

}
