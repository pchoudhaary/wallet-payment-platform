package com.einfochips.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.einfochips.enums.PaymentStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "payments")
public class Payment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 120)
	private String idempotencyKey;

	@Column(nullable = false, columnDefinition = "CHAR(64)")
	private String requestHash;

	@Column(nullable = false)
	private Long sourceWalletId;

	@Column(nullable = false)
	private Long destinationWalletId;

	@Column(nullable = false, columnDefinition = "CHAR(3)")
	private String currency;

	@Column(nullable = false, precision = 19, scale = 4)
	private BigDecimal amount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private PaymentStatus status;

	@Column(length = 60)
	private String failureCode;

	@Column(length = 100)
	private String correlationId;

	@Column(nullable = false)
	private LocalDateTime createdAt;

	@Column(nullable = false)
	private LocalDateTime updatedAt;

	/**
	 * Creates a payment after the service has validated and normalized the request.
	 */
	public Payment(String idempotencyKey, String requestHash, Long sourceWalletId, Long destinationWalletId,
			String currency, BigDecimal amount, String correlationId, LocalDateTime now) {
		this.idempotencyKey = idempotencyKey;
		this.requestHash = requestHash;
		this.sourceWalletId = sourceWalletId;
		this.destinationWalletId = destinationWalletId;
		this.currency = currency;
		this.amount = amount;
		this.status = PaymentStatus.INITIATED;
		this.correlationId = correlationId;
		this.createdAt = now;
		this.updatedAt = now;
	}
	
	/** Updates the payment status and records when it changed. */
	public void updateStatus(PaymentStatus status, String failureCode, LocalDateTime now) {
	    this.status = status;
	    this.failureCode = failureCode;
	    this.updatedAt = now;
	}

}
