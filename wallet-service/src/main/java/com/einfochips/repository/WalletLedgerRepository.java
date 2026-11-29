package com.einfochips.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.repository.Repository;

import com.einfochips.entity.WalletLedgerEntity;

public interface WalletLedgerRepository extends Repository<WalletLedgerEntity, Long> {

	<S extends WalletLedgerEntity> S save(S entry);

	Slice<WalletLedgerEntity> findByWalletIdOrderByCreatedAtDescIdDesc(Long walletId, Pageable pageable);
}
