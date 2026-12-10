package com.einfochips.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.einfochips.audit.AuditLog;
import com.einfochips.dto.CreditCommand;
import com.einfochips.dto.CreditResult;
import com.einfochips.dto.MutationOutcome;
import com.einfochips.dto.MutationRejection;
import com.einfochips.dto.WalletMutationRequest;
import com.einfochips.entity.WalletInboxEntity;
import com.einfochips.entity.WalletOutboxEntity;
import com.einfochips.enums.WalletOperationResult;
import com.einfochips.enums.WalletOperationType;
import com.einfochips.repository.WalletInboxRepository;
import com.einfochips.repository.WalletOutboxRepository;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class WalletCreditCommandService {

	private final WalletTransactions walletTransactions;
	private final WalletInboxRepository inbox;
	private final WalletOutboxRepository outbox;
	private final ObjectMapper objectMapper;

	// Commits the inbox row, wallet credit outcome, and result event together.
	@Transactional(isolation = Isolation.READ_COMMITTED)
	@AuditLog("WALLET_KAFKA_CREDIT")
	public void handle(CreditCommand command, WalletMutationRequest request) {
		String eventId = command.eventId().toString();
		Optional<WalletInboxEntity> existing = inbox.findByEventId(eventId);

		if (existing.isPresent()) {
			if (!existing.get().getOperationId().equals(command.operationId())) {
				throw new IllegalArgumentException("Event ID was already used for a different operation");
			}
			return;
		}

		LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);

		// MySQL's unique event ID also protects against simultaneous duplicate
		// deliveries.
		inbox.save(new WalletInboxEntity(eventId, command.operationId(), now));

		long walletId = command.destinationWalletId();
		BigDecimal amount = new BigDecimal(request.amount()).setScale(4);
		String hash = WalletCommandService.mutationHash(walletId, WalletOperationType.CREDIT, request.currency(),
				amount);

		// Reuse the wallet write. It joins this transaction and protects the balance.
		MutationOutcome outcome = walletTransactions.mutate(walletId, request, WalletOperationType.CREDIT, amount,
				"MUTATION:" + request.operationId(), hash);

		MutationRejection rejection = outcome.rejection();
		String resultEventId = UUID.randomUUID().toString();

		CreditResult result = new CreditResult(resultEventId, 1, command.paymentId(), command.operationId(),
				rejection == null ? WalletOperationResult.SUCCEEDED : WalletOperationResult.REJECTED,
				rejection == null ? null : rejection.code().name(), Instant.now(), command.correlationId());

		outbox.save(new WalletOutboxEntity(resultEventId, Long.toString(command.paymentId()),
				objectMapper.writeValueAsString(result), now));
	}

}
