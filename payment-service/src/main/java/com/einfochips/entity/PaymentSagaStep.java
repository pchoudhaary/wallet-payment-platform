package com.einfochips.entity;

import java.time.LocalDateTime;
import com.einfochips.enums.PaymentStepName;
import com.einfochips.enums.PaymentStepState;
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
@Table(name = "payment_saga_steps")
public class PaymentSagaStep {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private Long paymentId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private PaymentStepName stepName;

	@Column(nullable = false, length = 120)
	private String operationId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private PaymentStepState state;

	@Column(nullable = false)
	private int attempts;

	private LocalDateTime nextAttemptAt;

	@Column(length = 100)
	private String leaseOwner;

	private LocalDateTime leaseUntil;

	@Column(nullable = false)
	private LocalDateTime updatedAt;

	/** Creates a pending step with a stable Wallet operation ID. */
	public PaymentSagaStep(Long paymentId, PaymentStepName stepName, LocalDateTime nextAttemptAt, LocalDateTime now) {
		this.paymentId = paymentId;
		this.stepName = stepName;
		this.operationId = "PAY-" + paymentId + "-" + stepName.name();
		this.state = PaymentStepState.PENDING;
		this.nextAttemptAt = nextAttemptAt;
		this.updatedAt = now;
	}

	/**
	 * Records the worker lease and makes the step eligible again when it expires.
	 */
	public void claim(String owner, LocalDateTime until, LocalDateTime now) {
		this.leaseOwner = owner;
		this.leaseUntil = until;
		this.nextAttemptAt = until;
		this.attempts++;
		this.updatedAt = now;
	}
	
	/** Clears the current lease and sets the next time the step is eligible. */
	public void retryAt(LocalDateTime nextAttemptAt, LocalDateTime now) {
	    this.leaseOwner = null;
	    this.leaseUntil = null;
	    this.nextAttemptAt = nextAttemptAt;
	    this.updatedAt = now;
	}

	/** Records the final step state and clears its scheduling fields. */
	public void finish(PaymentStepState state, LocalDateTime now) {
	    this.state = state;
	    retryAt(null, now);
	}

}
