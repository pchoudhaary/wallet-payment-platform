package com.einfochips.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.einfochips.entity.WalletOperationEntity;

public interface WalletOperationRepository
        extends JpaRepository<WalletOperationEntity,Long> {

    Optional<WalletOperationEntity> findByOperationId(String operationId);
}
