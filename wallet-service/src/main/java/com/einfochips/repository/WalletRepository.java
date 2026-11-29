package com.einfochips.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.einfochips.entity.WalletEntity;

import jakarta.persistence.LockModeType;

public interface WalletRepository extends JpaRepository<WalletEntity, Long> {

	Optional<WalletEntity> findByCustomerIdAndCurrency(String customerId, String currency);
     
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select w from WalletEntity w where w.id=:id")
	Optional<WalletEntity> findByIdForUpdate(@Param("id") Long id);

}
