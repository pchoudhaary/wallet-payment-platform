package com.einfochips.entity;

import java.time.LocalDateTime;

import com.einfochips.enums.WalletCreditResultStatus;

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

@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "payment_inbox")
@Getter
public class PaymentInbox {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, columnDefinition = "CHAR(36)")
	private String eventId;

	@Column(nullable = false, length = 120)
	private String operationId;

	@Column(nullable = false)
	private Long paymentId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private WalletCreditResultStatus result;

	@Column(nullable = false)
	private LocalDateTime processedAt;

	/** Records the Wallet result in the same transaction as the Saga update. */
	public PaymentInbox(String eventId, String operationId, Long paymentId, WalletCreditResultStatus result,
			LocalDateTime processedAt) {
		this.eventId = eventId;
		this.operationId = operationId;
		this.paymentId = paymentId;
		this.result = result;
		this.processedAt = processedAt;
	}

}
