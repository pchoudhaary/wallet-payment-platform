package com.einfochips.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.einfochips.dto.MutationRejection;
import com.einfochips.dto.WalletOperationResponse;
import com.einfochips.dto.WalletResponse;
import com.einfochips.entity.WalletEntity;
import com.einfochips.entity.WalletOperationEntity;
import com.einfochips.enums.WalletErrorCode;
import com.einfochips.enums.WalletOperationResult;
import com.einfochips.exception.WalletException;
import com.einfochips.repository.WalletOperationRepository;
import com.einfochips.repository.WalletRepository;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class WalletQueryService {

	private final WalletRepository walletRepository;
	private final WalletOperationRepository operationRepository;
	private final ObjectMapper objectMapper;

	@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
	public WalletResponse getWallet(Long walletId) {
		WalletEntity wallet = walletRepository.findById(walletId)
				.orElseThrow(() -> new WalletException(WalletErrorCode.WALLET_NOT_FOUND, "Wallet was not found"));

		return new WalletResponse(wallet.getId(), wallet.getCurrency(), wallet.getBalance().toPlainString(),
				wallet.getStatus());
	}

	@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
	public WalletOperationResponse getMutationOutcome(String operationId) {
		// Payment Service uses the original ID. The prefix is only for the database
		// lookup.
		WalletOperationEntity operation = operationRepository.findByOperationId("MUTATION:" + operationId).orElseThrow(
				() -> new WalletException(WalletErrorCode.OPERATION_NOT_FOUND, "No committed outcome was found"));

		String reason = null;
		if (operation.getOperationResult() == WalletOperationResult.REJECTED) {
			MutationRejection rejection = objectMapper.readValue(operation.getResponseJson(), MutationRejection.class);
			reason = rejection.code().name();
		}

		return new WalletOperationResponse(operation.getWalletId(), operationId, operation.getOperationType(),
				operation.getOperationResult(), reason);
	}
}
