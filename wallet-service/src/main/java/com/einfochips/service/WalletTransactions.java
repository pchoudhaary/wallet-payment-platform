package com.einfochips.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.einfochips.dto.CreateWalletRequest;
import com.einfochips.dto.MutationOutcome;
import com.einfochips.dto.MutationRejection;
import com.einfochips.dto.WalletMutationRequest;
import com.einfochips.dto.WalletMutationResponse;
import com.einfochips.dto.WalletResponse;
import com.einfochips.entity.WalletEntity;
import com.einfochips.entity.WalletLedgerEntity;
import com.einfochips.entity.WalletOperationEntity;
import com.einfochips.enums.WalletErrorCode;
import com.einfochips.enums.WalletLedgerEntryType;
import com.einfochips.enums.WalletOperationResult;
import com.einfochips.enums.WalletOperationType;
import com.einfochips.enums.WalletStatus;
import com.einfochips.exception.WalletException;
import com.einfochips.repository.WalletLedgerRepository;
import com.einfochips.repository.WalletOperationRepository;
import com.einfochips.repository.WalletRepository;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class WalletTransactions {

	private final WalletRepository walletRepository;
	private final WalletOperationRepository operationRepository;
	private final WalletLedgerRepository ledgerRepository;
	private final ObjectMapper objectMapper;
     
	// Creates a wallet and saves the response together. If this request was already handled, returns the saved response.
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public WalletResponse create(CreateWalletRequest request, String key, String requestHash) {
		WalletOperationEntity existing = operationRepository.findByOperationId(key).orElse(null);

		if (existing != null) {
			return replay(existing, requestHash, WalletResponse.class);
		}

		LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
		WalletEntity wallet = walletRepository.save(new WalletEntity(request.customerId(), request.currency(), now));

		WalletResponse response = new WalletResponse(wallet.getId(), wallet.getCurrency(),
				wallet.getBalance().toPlainString(), wallet.getStatus());

		// The wallet and the response used for retries must commit together.
		saveOutcome(key, wallet.getId(), WalletOperationType.CREATE, requestHash, WalletOperationResult.SUCCEEDED,
				response, now);

		return response;
	}
  
	// After a duplicate insert fails, checks whether we can return a saved response or whether the customer already has a wallet.
	@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
	public WalletResponse recoverCreation(CreateWalletRequest request, String key, String requestHash,
			DataIntegrityViolationException originalFailure) {
		WalletOperationEntity existing = operationRepository.findByOperationId(key).orElse(null);

		if (existing != null) {
			return replay(existing, requestHash, WalletResponse.class);
		}

		if (walletRepository.existsByCustomerIdAndCurrency(request.customerId(), request.currency())) {
			throw new WalletException(WalletErrorCode.WALLET_ALREADY_EXISTS,
					"A wallet already exists for this customer and currency");
		}

		throw originalFailure;
	}
    
	
	// Locks the wallet, checks its balance, and saves the new balance, operation result, and ledger entry together.
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public MutationOutcome mutate(Long walletId, WalletMutationRequest request, WalletOperationType type,
			BigDecimal amount, String key, String requestHash) {
		// Different operation IDs can still compete for the same balance.
		WalletEntity wallet = walletRepository.findByIdForUpdate(walletId).orElse(null);

		// Check after locking so a waiting retry can see the first request's committed
		// result.
		WalletOperationEntity existing = operationRepository.findByOperationId(key).orElse(null);

		if (existing != null) {
			return replayMutation(existing, requestHash);
		}

		LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);

		if (wallet == null) {
			return reject(key, walletId, type, requestHash, now, WalletErrorCode.WALLET_NOT_FOUND,
					"Wallet was not found");
		}

		if (wallet.getStatus() != WalletStatus.ACTIVE) {
			return reject(key, walletId, type, requestHash, now, WalletErrorCode.WALLET_INACTIVE, "Wallet is inactive");
		}

		if (!wallet.getCurrency().equals(request.currency())) {
			return reject(key, walletId, type, requestHash, now, WalletErrorCode.CURRENCY_MISMATCH,
					"Request currency must match the wallet currency");
		}

		boolean debit = type == WalletOperationType.DEBIT;
		BigDecimal balanceAfter = debit ? wallet.getBalance().subtract(amount) : wallet.getBalance().add(amount);

		if (balanceAfter.signum() < 0) {
			return reject(key, walletId, type, requestHash, now, WalletErrorCode.INSUFFICIENT_FUNDS,
					"Wallet balance is too low");
		}

		// The balance and amount both have four decimal places.
		// DECIMAL(19,4) allows at most 19 digits in total.
		if (balanceAfter.precision() > 19) {
			return reject(key, walletId, type, requestHash, now, WalletErrorCode.BALANCE_LIMIT_EXCEEDED,
					"The resulting balance cannot be stored");
		}

		// Hibernate tracks the wallet change. A failure in either insert rolls it back
		// too.
		wallet.changeBalance(balanceAfter, now);

		WalletMutationResponse response = new WalletMutationResponse(walletId, request.operationId(), type,
				wallet.getCurrency(), amount.toPlainString(), balanceAfter.toPlainString());

		saveOutcome(key, walletId, type, requestHash, WalletOperationResult.SUCCEEDED, response, now);

		ledgerRepository.save(new WalletLedgerEntity(walletId, request.operationId(),
				debit ? WalletLedgerEntryType.DEBIT : WalletLedgerEntryType.CREDIT, amount, balanceAfter, now));

		return new MutationOutcome(response, null);
	}
	
	// After a duplicate write rolls back, looks for the result that the other request saved.
	@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
	public MutationOutcome recoverMutation(String key, String requestHash,
			DataIntegrityViolationException originalFailure) {
		WalletOperationEntity operation = operationRepository.findByOperationId(key).orElseThrow(() -> originalFailure);

		return replayMutation(operation, requestHash);
	}

	// Saves why the request was rejected. The wallet balance stays the same.
	private MutationOutcome reject(String key, Long walletId, WalletOperationType type, String requestHash,
			LocalDateTime now, WalletErrorCode code, String message) {
		MutationRejection rejection = new MutationRejection(code, message);

		saveOutcome(key, walletId, type, requestHash, WalletOperationResult.REJECTED, rejection, now);

		// Return the rejection so it can commit. The command service maps it to an API
		// error.
		return new MutationOutcome(null, rejection);
	}
    
	// Saves the request details and result so we can answer a retry.
	private void saveOutcome(String key, Long walletId, WalletOperationType type, String requestHash,
			WalletOperationResult result, Object response, LocalDateTime now) {
		operationRepository.save(new WalletOperationEntity(key, walletId, type, requestHash, result,
				objectMapper.writeValueAsString(response), now));
	}
    
	// Returns the saved success or rejection for a debit or credit.
	private MutationOutcome replayMutation(WalletOperationEntity operation, String requestHash) {
		if (operation.getOperationResult() == WalletOperationResult.REJECTED) {
			return new MutationOutcome(null, replay(operation, requestHash, MutationRejection.class));
		}

		return new MutationOutcome(replay(operation, requestHash, WalletMutationResponse.class), null);
	}
    
	
	private <T> T replay(WalletOperationEntity operation, String requestHash, Class<T> responseType) {
		if (!operation.getRequestHash().equals(requestHash)) {
			throw new WalletException(WalletErrorCode.IDEMPOTENCY_CONFLICT,
					"The same key was already used with a different request");
		}

		return objectMapper.readValue(operation.getResponseJson(), responseType);
	}

}
