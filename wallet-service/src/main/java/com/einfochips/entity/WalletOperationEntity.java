package com.einfochips.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import com.einfochips.enums.WalletOperationResult;
import com.einfochips.enums.WalletOperationType;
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
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

@Entity
@Table(name = "wallet_operations")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@RequiredArgsConstructor
public class WalletOperationEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@NonNull
	@Column(name = "operation_id", nullable = false, length = 129)
	private String operationId;

	@NonNull
	@Column(name = "wallet_id", nullable = false)
	private Long walletId;

	@NonNull
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "operation_type", nullable = false, length = 20)
	private WalletOperationType operationType;

	@NonNull
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(name = "request_hash", nullable = false, length = 64)
	private String requestHash;

	@NonNull
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "result_status", nullable = false, length = 20)
	private WalletOperationResult operationResult;

	@NonNull
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "response_json", nullable = false)
	private String responseJson;

	@NonNull
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

}
