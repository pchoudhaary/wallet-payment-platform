package com.einfochips.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.SQLException;
import java.util.HexFormat;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.einfochips.audit.AuditLog;
import com.einfochips.dto.CreateWalletRequest;
import com.einfochips.dto.MutationOutcome;
import com.einfochips.dto.WalletMutationRequest;
import com.einfochips.dto.WalletMutationResponse;
import com.einfochips.dto.WalletResponse;
import com.einfochips.enums.WalletOperationType;
import com.einfochips.exception.WalletException;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class WalletCommandService {

	private static final int MYSQL_DUPLICATE_KEY = 1062;

	private final WalletTransactions transactions;

	// Reject an enclosing transaction so the write can finish before recovery runs.
	@Transactional(propagation = Propagation.NEVER)
	@AuditLog("WALLET_CREATE")
	public WalletResponse createWallet(String idempotencyKey, CreateWalletRequest request) {
		String operationKey = "CREATE:" + idempotencyKey;
		String customerId = request.customerId();
		String requestHash = sha256("v1|" + customerId.length() + "|" + customerId + "|" + request.currency());

		try {
			return transactions.create(request, operationKey, requestHash);
		} catch (DataIntegrityViolationException failure) {
			if (!isDuplicateKey(failure)) {
				throw failure;
			}

			// The losing write has rolled back. Read the winning request in a fresh
			// transaction.
			return transactions.recoverCreation(request, operationKey, requestHash, failure);
		}
	}

	@Transactional(propagation = Propagation.NEVER)
	@AuditLog("WALLET_DEBIT")
	public WalletMutationResponse debit(Long walletId, WalletMutationRequest request) {
		return mutate(walletId, request, WalletOperationType.DEBIT);
	}

	@Transactional(propagation = Propagation.NEVER)
	@AuditLog("WALLET_CREDIT")
	public WalletMutationResponse credit(Long walletId, WalletMutationRequest request) {
		return mutate(walletId, request, WalletOperationType.CREDIT);
	}

	private WalletMutationResponse mutate(Long walletId, WalletMutationRequest request, WalletOperationType type) {
		// Both "300" and "300.0000" represent the same request amount.
		BigDecimal amount = new BigDecimal(request.amount()).setScale(4);
		String operationKey = "MUTATION:" + request.operationId();
		String requestHash = sha256(
				"v1|" + type.name() + "|" + walletId + "|" + request.currency() + "|" + amount.toPlainString());

		MutationOutcome outcome;

		try {
			outcome = transactions.mutate(walletId, request, type, amount, operationKey, requestHash);
		} catch (DataIntegrityViolationException failure) {
			if (!isDuplicateKey(failure)) {
				throw failure;
			}

			outcome = transactions.recoverMutation(operationKey, requestHash, failure);
		}

		// The saved rejection is committed before we return an error to the client.
		if (outcome.rejection() != null) {
			throw new WalletException(outcome.rejection().code(), outcome.rejection().message());
		}

		return outcome.response();
	}

	private static boolean isDuplicateKey(Throwable failure) {
		for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
			if (cause instanceof SQLException sqlException && sqlException.getErrorCode() == MYSQL_DUPLICATE_KEY) {
				return true;
			}
		}
		return false;
	}

	// REST and Kafka use the same hash when they handle the same wallet operation.
	static String mutationHash(Long walletId, WalletOperationType type, String currency, BigDecimal amount) {
		return sha256("v1|" + type.name() + "|" + walletId + "|" + currency + "|" + amount.toPlainString());
	}

	private static String sha256(String value) {
		try {
			byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hash);
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is unavailable", exception);
		}
	}
}
