package com.einfochips.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Currency;
import java.util.HexFormat;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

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
import com.einfochips.exception.WalletException;
import com.einfochips.repository.WalletLedgerRepository;
import com.einfochips.repository.WalletOperationRepository;
import com.einfochips.repository.WalletRepository;

import tools.jackson.databind.ObjectMapper;

@Service
public class WalletCommandService {

	private static final int MYSQL_DUPLICATE_KEY = 1062;
	private static final BigDecimal MAX_BALANCE = new BigDecimal("999999999999999.9999");

	private final WalletRepository walletRepository;
	private final WalletOperationRepository operationRepository;
	private final WalletLedgerRepository ledgerRepository;
	private final ObjectMapper objectMapper;
	private final TransactionTemplate walletWriteTransaction;

	public WalletCommandService(WalletRepository walletRepository, WalletOperationRepository operationRepository,
			WalletLedgerRepository ledgerRepository, ObjectMapper objectMapper,
			PlatformTransactionManager transactionManager) {
		this.walletRepository = walletRepository;
		this.operationRepository = operationRepository;
		this.objectMapper = objectMapper;
		this.ledgerRepository = ledgerRepository;
		this.walletWriteTransaction = new TransactionTemplate(transactionManager);
		this.walletWriteTransaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
		this.walletWriteTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	public WalletResponse createWallet(String idempotencyKey, CreateWalletRequest request) {
		validateCurrency(request.currency());

		String operationId = "CREATE:" + idempotencyKey;
		String requestHash = hashCreateRequest(request);

		try {
			return walletWriteTransaction.execute(status -> createOrReplay(request, operationId, requestHash));
		} catch (DataIntegrityViolationException exception) {
			if (!isDuplicateKey(exception)) {
				throw exception;
			}

			return walletWriteTransaction
					.execute(status -> resolveDuplicate(request, operationId, requestHash, exception));
		}
	}

	public WalletMutationResponse debit(Long walletId, WalletMutationRequest request) {
		return mutate(walletId, request, WalletOperationType.DEBIT);
	}

	public WalletMutationResponse credit(Long walletId, WalletMutationRequest request) {
		return mutate(walletId, request, WalletOperationType.CREDIT);
	}

	private WalletMutationResponse mutate(Long walletId, WalletMutationRequest request, WalletOperationType type) {

		validateCurrency(request.currency());

		BigDecimal amount = parseAmount(request.amount());

		String operationKey = "MUTATION:" + request.operationId();
		String requestHash = sha256(
				"v1|" + type.name() + "|" + walletId + "|" + request.currency() + "|" + amount.toPlainString());

		MutationOutcome outcome;

		try {
			outcome = walletWriteTransaction
					.execute(status -> applyMutation(walletId, request, type, amount, operationKey, requestHash));
		} catch (DataIntegrityViolationException exception) {
			if (!isDuplicateKey(exception)) {
				throw exception;
			}

			outcome = walletWriteTransaction.execute(status -> operationRepository.findByOperationId(operationKey)
					.map(operation -> replayMutation(operation, requestHash)).orElseThrow(() -> exception));

		}

		if (outcome.rejection() != null) {
			throw new WalletException(outcome.rejection().code(), outcome.rejection().message());
		}

		return outcome.response();
	}

	private MutationOutcome applyMutation(Long walletId, WalletMutationRequest request, WalletOperationType type,
			BigDecimal amount, String operationKey, String requestHash) {

		Optional<WalletEntity> lockedWallet = walletRepository.findByIdForUpdate(walletId);
		Optional<WalletOperationEntity> existing = operationRepository.findByOperationId(operationKey);

		if (existing.isPresent()) {
			return replayMutation(existing.get(), requestHash);
		}

		LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);

		if (lockedWallet.isEmpty()) {
			return reject(walletId, type, operationKey, requestHash, now, WalletErrorCode.WALLET_NOT_FOUND,
					"Wallet was not found");
		}

		WalletEntity wallet = lockedWallet.get();

		if (!wallet.getCurrency().equals(request.currency())) {
			return reject(walletId, type, operationKey, requestHash, now, WalletErrorCode.CURRENCY_MISMATCH,
					"Request currency must match the wallet currency");
		}

		boolean debit = type == WalletOperationType.DEBIT;

		BigDecimal balanceAfter = debit ? wallet.getBalance().subtract(amount) : wallet.getBalance().add(amount);

		if (balanceAfter.signum() < 0) {
			return reject(walletId, type, operationKey, requestHash, now, WalletErrorCode.INSUFFICIENT_FUNDS,
					"Wallet balance is too low");
		}

		if (balanceAfter.compareTo(MAX_BALANCE) > 0) {
			return reject(walletId, type, operationKey, requestHash, now, WalletErrorCode.BALANCE_LIMIT_EXCEEDED,
					"Credit would exceed the maximum wallet balance");
		}

		wallet.checkBalance(balanceAfter, now);

		WalletMutationResponse response = new WalletMutationResponse(walletId, request.operationId(), type,
				wallet.getCurrency(), amount.toPlainString(), balanceAfter.toPlainString());

		operationRepository.save(new WalletOperationEntity(operationKey, walletId, type, requestHash,
				WalletOperationResult.SUCCEEDED, objectMapper.writeValueAsString(response), now));

		ledgerRepository.save(new WalletLedgerEntity(walletId, request.operationId(),
				debit ? WalletLedgerEntryType.DEBIT : WalletLedgerEntryType.CREDIT, amount, balanceAfter, now));

		return new MutationOutcome(response, null);

	}

	private MutationOutcome reject(Long walletId, WalletOperationType type, String operationKey, String requestHash,
			LocalDateTime now, WalletErrorCode code, String message) {
		MutationRejection rejection = new MutationRejection(code, message);

		operationRepository.save(new WalletOperationEntity(operationKey, walletId, type, requestHash,
				WalletOperationResult.REJECTED, objectMapper.writeValueAsString(rejection), now));

		return new MutationOutcome(null, rejection);
	}

	private MutationOutcome replayMutation(WalletOperationEntity operation, String requestHash) {
		if (!operation.getRequestHash().equals(requestHash)) {
			throw new WalletException(WalletErrorCode.IDEMPOTENCY_CONFLICT,
					"Operation ID was already used with a different request");
		}

		if (operation.getOperationResult() == WalletOperationResult.REJECTED) {
			MutationRejection rejection = objectMapper.readValue(operation.getResponseJson(), MutationRejection.class);
			return new MutationOutcome(null, rejection);
		}

		WalletMutationResponse response = objectMapper.readValue(operation.getResponseJson(),
				WalletMutationResponse.class);
		return new MutationOutcome(response, null);
	}
	
	
	

	private WalletResponse createOrReplay(CreateWalletRequest request, String operationId, String requestHash) {

		Optional<WalletOperationEntity> existing = operationRepository.findByOperationId(operationId);

		if (existing.isPresent()) {
			return replay(existing.get(), requestHash);
		}

		LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);

		WalletEntity wallet = walletRepository.save(new WalletEntity(request.customerId(), request.currency(), now));

		WalletResponse response = new WalletResponse(wallet.getId(), wallet.getCurrency(),
				wallet.getBalance().toPlainString(), wallet.getStatus());

		operationRepository.save(new WalletOperationEntity(operationId, wallet.getId(), WalletOperationType.CREATE,
				requestHash, WalletOperationResult.SUCCEEDED, objectMapper.writeValueAsString(response), now));

		return response;

	}

	private WalletResponse resolveDuplicate(CreateWalletRequest request, String operationId, String requestHash,
			DataIntegrityViolationException originalFailure) {

		Optional<WalletOperationEntity> existing = operationRepository.findByOperationId(operationId);

		if (existing.isPresent()) {
			return replay(existing.get(), requestHash);
		}

		if (walletRepository.findByCustomerIdAndCurrency(request.customerId(), request.currency()).isPresent()) {
			throw new WalletException(WalletErrorCode.WALLET_ALREADY_EXISTS,
					"A wallet already exists for this customer and currency");
		}

		throw originalFailure;

	}

	private WalletResponse replay(WalletOperationEntity operation, String requestHash) {
		if (!operation.getRequestHash().equals(requestHash)) {
			throw new WalletException(WalletErrorCode.IDEMPOTENCY_CONFLICT,
					"Idempotency-Key was already used with a different request");
		}

		return objectMapper.readValue(operation.getResponseJson(), WalletResponse.class);
	}

	private static boolean isDuplicateKey(Throwable failure) {
		for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
			if (cause instanceof SQLException sqlException && sqlException.getErrorCode() == MYSQL_DUPLICATE_KEY) {
				return true;
			}
		}

		return false;
	}

	private static void validateCurrency(String currency) {

		try {
			Currency.getInstance(currency);
		} catch (IllegalArgumentException exception) {

			throw new WalletException(WalletErrorCode.INVALID_REQUEST, "Currency must be a recognized currency code");
		}
	}

	private static BigDecimal parseAmount(String value) {
		BigDecimal amount;
		try {
			amount = new BigDecimal(value);
		} catch (NumberFormatException exception) {
			throw new WalletException(WalletErrorCode.INVALID_REQUEST, "Amount must be a decimal number");
		}

		if (amount.signum() <= 0 || amount.scale() > 4 || amount.compareTo(MAX_BALANCE) > 0) {
			throw new WalletException(WalletErrorCode.INVALID_REQUEST, "Amount must be positive and fit DECIMAL(19,4)");
		}

		return amount.setScale(4);
	}

	private static String hashCreateRequest(CreateWalletRequest request) {
		String customerId = request.customerId();
		return sha256("v1|" + customerId.length() + "|" + customerId + "|" + request.currency());
	}

	private static String sha256(String value) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is unavailable", exception);
		}
	}

}
