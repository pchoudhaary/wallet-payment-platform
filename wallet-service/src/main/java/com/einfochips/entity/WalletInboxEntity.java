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
@Table(name = "wallet_inbox")
@Getter
@NoArgsConstructor
public class WalletInboxEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "event_id", nullable = false, columnDefinition = "CHAR(36)")
	private String eventId;

	@Column(name = "operation_id", nullable = false, length = 120)
	private String operationId;

	@Column(name = "processed_at", nullable = false)
	private LocalDateTime processedAt;

	// Records the credit command so a repeat delivery can be skipped.
	public WalletInboxEntity(String eventId, String operationId, LocalDateTime now) {
		this.eventId = eventId;
		this.operationId = operationId;
		this.processedAt = now;
	}

}
