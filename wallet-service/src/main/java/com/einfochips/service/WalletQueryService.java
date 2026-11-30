package com.einfochips.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.einfochips.dto.WalletResponse;
import com.einfochips.entity.WalletEntity;
import com.einfochips.enums.WalletErrorCode;
import com.einfochips.exception.WalletException;
import com.einfochips.repository.WalletRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class WalletQueryService {

	private final WalletRepository walletRepository;

	@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
	public WalletResponse getWallet(Long walletId) {

		WalletEntity wallet = walletRepository.findById(walletId)
				.orElseThrow(() -> new WalletException(WalletErrorCode.WALLET_NOT_FOUND, "Wallet was not found"));

		return new WalletResponse(wallet.getId(), wallet.getCurrency(), wallet.getBalance().toPlainString(),
				wallet.getStatus());
	}

}
