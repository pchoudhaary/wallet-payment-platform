package com.einfochips.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.einfochips.entity.WalletEntity;

import jakarta.persistence.LockModeType;

public interface WalletRepository extends JpaRepository<WalletEntity, Long> {

	// Checks whether this customer already has a wallet in this currency.
	boolean existsByCustomerIdAndCurrency(String customerId, String currency);

	// Locks the wallet before the service reads and changes its balance.
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select w from WalletEntity w where w.id = :id")
	Optional<WalletEntity> findByIdForUpdate(@Param("id") Long id);;

}
