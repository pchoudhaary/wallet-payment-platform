package com.einfochips.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.Immutable;
import com.einfochips.enums.WalletLedgerEntryType;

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
@Table(name="wallet_ledger")
@Immutable
@Getter
@NoArgsConstructor
@RequiredArgsConstructor
public class WalletLedgerEntity {
	
	@Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NonNull
    @Column(name = "wallet_id", nullable = false)
    private Long walletId;

    // Keep the original ID from the request for ledger history.
    @NonNull
    @Column(name = "operation_id", nullable = false, length = 120)
    private String operationId;

    @NonNull
    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type", nullable = false, columnDefinition = "VARCHAR(20)")
    private WalletLedgerEntryType entryType;

    @NonNull
    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @NonNull
    @Column(name = "balance_after", nullable = false, precision = 19, scale = 4)
    private BigDecimal balanceAfter;

    @NonNull
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

}
