package com.einfochips.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.einfochips.entity.WalletOperationEntity;

public interface WalletOperationRepository extends JpaRepository<WalletOperationEntity, Long> {

	// Finds the saved outcome by its stored key, such as MUTATION:PAY-9001-DEBIT.
	Optional<WalletOperationEntity> findByOperationId(String operationId);
}
