package com.einfochips.repository;

import org.springframework.data.repository.Repository;

import com.einfochips.entity.WalletLedgerEntity;

public interface WalletLedgerRepository extends Repository<WalletLedgerEntity, Long> {

	 // The service passes a new entry with no ID so JPA inserts it.
    <S extends WalletLedgerEntity> S save(S entry);
}
