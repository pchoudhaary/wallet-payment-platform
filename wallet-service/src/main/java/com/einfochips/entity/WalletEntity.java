package com.einfochips.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.einfochips.enums.WalletStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "wallets")
@Getter
@NoArgsConstructor
public class WalletEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "customer_id", nullable = false, length = 100, updatable = false)
	private String customerId;

	@Column(nullable = false, columnDefinition = "CHAR(3)", updatable = false)
	private String currency;

	@Column(nullable = false, precision = 19, scale = 4)
	private BigDecimal balance;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "VARCHAR(20)")
	private WalletStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	// Creates an active wallet with a zero balance.
	public WalletEntity(String customerId, String currency, LocalDateTime now) {
		this.customerId = customerId;
		this.currency = currency;
		this.balance = BigDecimal.ZERO.setScale(4);
		this.status = WalletStatus.ACTIVE;
		this.createdAt = now;
		this.updatedAt = now;
	}

	// Applies the balance after the service has checked it while holding the wallet
	// lock.
	public void changeBalance(BigDecimal newBalance, LocalDateTime now) {
		this.balance = newBalance;
		this.updatedAt = now;
	}

}
