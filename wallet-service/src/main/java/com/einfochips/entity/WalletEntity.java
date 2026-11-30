package com.einfochips.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import com.einfochips.enums.WalletStatus;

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
@Table(name = "wallets")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WalletEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "customer_id", nullable = false, length = 100, updatable = false)
	private String customerId;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(name = "currency", nullable = false, length = 3, updatable = false)
	private String currency;

	@Column(name = "balance", nullable = false, precision = 19, scale = 4)
	private BigDecimal balance;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "status", nullable = false, length = 20)
	private WalletStatus status;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	public WalletEntity(String customerId, String currency, LocalDateTime now) {
		this.customerId = customerId;
		this.currency = currency;
		this.balance = BigDecimal.ZERO.setScale(4);
		this.status = WalletStatus.ACTIVE;
		this.createdAt = now;
		this.updatedAt = now;
	}

	public void checkBalance(BigDecimal newBalance, LocalDateTime now) {
		if (newBalance.signum() < 0) {
			throw new IllegalArgumentException("\"Wallet balance cannot be negative");
		}

		this.balance = newBalance;
		this.updatedAt = now;
	}
	


}
