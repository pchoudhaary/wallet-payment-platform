package com.einfochips.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.Immutable;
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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

@Entity
@Table(name = "wallet_operations")
@Immutable
@Getter
@NoArgsConstructor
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
	@Column(name = "operation_type", nullable = false, columnDefinition = "VARCHAR(20)")
	private WalletOperationType operationType;

	@NonNull
	@Column(name = "request_hash", nullable = false, columnDefinition = "CHAR(64)")
	private String requestHash;

	@NonNull
	@Enumerated(EnumType.STRING)
	@Column(name = "result_status", nullable = false, columnDefinition = "VARCHAR(20)")
	private WalletOperationResult operationResult;

	// Stores the original response so a retry can return the same result.
	@NonNull
	@Column(name = "response_json", nullable = false, columnDefinition = "JSON")
	private String responseJson;

	@NonNull
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

}
