package com.einfochips;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.einfochips.dto.CreateWalletRequest;
import com.einfochips.dto.WalletMutationRequest;
import com.einfochips.dto.WalletMutationResponse;
import com.einfochips.dto.WalletOperationResponse;
import com.einfochips.dto.WalletResponse;
import com.einfochips.entity.WalletLedgerEntity;
import com.einfochips.entity.WalletOperationEntity;
import com.einfochips.enums.WalletErrorCode;
import com.einfochips.enums.WalletOperationResult;
import com.einfochips.exception.WalletException;
import com.einfochips.repository.WalletLedgerRepository;
import com.einfochips.repository.WalletOperationRepository;
import com.einfochips.service.WalletCommandService;
import com.einfochips.service.WalletQueryService;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(locations = "classpath:/application-test.properties")
public class WalletMySqlIntegrationTest {

	@Autowired
	private WalletCommandService commandService;

	@Autowired
	private WalletQueryService queryService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@PersistenceContext
	private EntityManager entityManager;

	@MockitoSpyBean
	private WalletOperationRepository operationRepository;

	@MockitoSpyBean
	private WalletLedgerRepository ledgerRepository;

	@BeforeEach
	void verifyTestDatabase() {
		assertEquals("wallet_test", jdbcTemplate.queryForObject("SELECT DATABASE()", String.class),
				"Integration tests must use wallet_test");
	}

	@Test
	void rollsBackWalletCreationWhenOutcomeSaveFails() {
		String customerId = unique("customer");
		String key = unique("create");

		doAnswer(invocation -> {
			// Prove the insert reached MySQL before we force the next write to fail.
			assertEquals(1L, count("SELECT COUNT(*) FROM wallets WHERE customer_id = ?", customerId));
			throw new InjectedWriteFailure();
		}).when(operationRepository).save(any(WalletOperationEntity.class));

		assertThrows(InjectedWriteFailure.class,
				() -> commandService.createWallet(key, new CreateWalletRequest(customerId, "INR")));

		// These queries run after Spring has rolled back the service transaction.
		assertEquals(0L, count("SELECT COUNT(*) FROM wallets WHERE customer_id = ?", customerId));
		assertEquals(0L, operationCount("CREATE:" + key));
	}

	@Test
	void replaysCreationAndRejectsChangedRequestWithSameKey() {
		String key = unique("create");
		String customerId = unique("customer");
		CreateWalletRequest request = new CreateWalletRequest(customerId, "INR");

		WalletResponse original = commandService.createWallet(key, request);
		commandService.credit(original.walletId(), mutation(unique("credit"), "50"));

		// A create retry returns the original response, even after the balance changes.
		assertEquals(original, commandService.createWallet(key, request));
		assertEquals("0.0000", original.balance());
		assertBalance(original.walletId(), "50.0000");

		WalletException conflict = assertThrows(WalletException.class,
				() -> commandService.createWallet(key, new CreateWalletRequest(customerId, "USD")));

		assertEquals(WalletErrorCode.IDEMPOTENCY_CONFLICT, conflict.getCode());
		assertEquals(1L, operationCount("CREATE:" + key));
	}

	@Test
	void transfersBetweenWalletsAndReplaysCreditWithoutAddingLedgerRow() {
		Long sender = createWallet();
		Long receiver = createWallet();
		commandService.credit(sender, mutation(unique("fund"), "1000"));

		String debitId = unique("transfer-debit");
		String creditId = unique("transfer-credit");

		commandService.debit(sender, mutation(debitId, "300"));
		WalletMutationResponse original = commandService.credit(receiver, mutation(creditId, "300"));

		assertEquals(original, commandService.credit(receiver, mutation(creditId, "300.0000")));

		WalletException conflict = assertThrows(WalletException.class,
				() -> commandService.credit(receiver, mutation(creditId, "301")));

		assertEquals(WalletErrorCode.IDEMPOTENCY_CONFLICT, conflict.getCode());
		assertBalance(sender, "700.0000");
		assertBalance(receiver, "300.0000");
		assertEquals(1L, ledgerCount(debitId));
		assertEquals(1L, ledgerCount(creditId));
		assertEquals(WalletOperationResult.SUCCEEDED, queryService.getMutationOutcome(debitId).result());
		assertEquals(WalletOperationResult.SUCCEEDED, queryService.getMutationOutcome(creditId).result());
	}

	@Test
	void rollsBackReceiverCreditWhenLedgerSaveFailsAfterSenderDebitCommits() {
		Long sender = createWallet();
		Long receiver = createWallet();
		commandService.credit(sender, mutation(unique("fund"), "1000"));

		String debitId = unique("transfer-debit");
		String creditId = unique("transfer-credit");
		commandService.debit(sender, mutation(debitId, "300"));

		doAnswer(invocation -> {
			// Flush sends the pending credit SQL to MySQL before commit.
			entityManager.flush();
			assertBalance(receiver, "300.0000");
			assertEquals(1L, operationCount("MUTATION:" + creditId));
			throw new InjectedWriteFailure();
		}).when(ledgerRepository).save(any(WalletLedgerEntity.class));

		assertThrows(InjectedWriteFailure.class, () -> commandService.credit(receiver, mutation(creditId, "300")));

		// The sender's debit committed earlier. Only the receiver's credit rolls back.
		assertBalance(sender, "700.0000");
		assertEquals(1L, ledgerCount(debitId));
		assertBalance(receiver, "0.0000");
		assertEquals(0L, operationCount("MUTATION:" + creditId));
		assertEquals(0L, ledgerCount(creditId));
	}

	@Test
	void concurrentDebitsAllowOnlyOneWithdrawal() throws Exception {
		Long walletId = createWallet();
		commandService.credit(walletId, mutation(unique("fund"), "1000"));

		// Use different IDs so the service treats these as two independent withdrawals.
		String firstId = unique("concurrent-debit");
		String secondId = unique("concurrent-debit");
		CyclicBarrier start = new CyclicBarrier(2);
		ExecutorService workers = Executors.newFixedThreadPool(2);

		try {
			Future<String> first = workers.submit(() -> debitAfterBarrier(walletId, firstId, start));
			Future<String> second = workers.submit(() -> debitAfterBarrier(walletId, secondId, start));

			String firstResult = first.get(15, TimeUnit.SECONDS);
			String secondResult = second.get(15, TimeUnit.SECONDS);

			assertEquals(Set.of("SUCCEEDED", "INSUFFICIENT_FUNDS"), Set.copyOf(List.of(firstResult, secondResult)));
			assertBalance(walletId, "300.0000");
			assertEquals(1L, ledgerCount(firstId) + ledgerCount(secondId));

			String rejectedId = "INSUFFICIENT_FUNDS".equals(firstResult) ? firstId : secondId;
			WalletOperationResponse rejection = queryService.getMutationOutcome(rejectedId);

			assertEquals(WalletOperationResult.REJECTED, rejection.result());
			assertEquals("INSUFFICIENT_FUNDS", rejection.reasonCode());
		} finally {
			workers.shutdownNow();
		}
	}

	@Test
	void mysqlRejectsLedgerUpdatesAndDeletes() {
		Long walletId = createWallet();
		String operationId = unique("immutable-credit");

		commandService.credit(walletId, mutation(operationId, "100"));
		assertEquals(1L, ledgerCount(operationId));

		// Use SQL directly to test the MySQL triggers independently of Hibernate.
		DataAccessException updateFailure = assertThrows(DataAccessException.class, () -> jdbcTemplate
				.update("UPDATE wallet_ledger SET amount = amount + 1 WHERE operation_id = ?", operationId));

		DataAccessException deleteFailure = assertThrows(DataAccessException.class,
				() -> jdbcTemplate.update("DELETE FROM wallet_ledger WHERE operation_id = ?", operationId));

		assertLedgerTriggerFailure(updateFailure);
		assertLedgerTriggerFailure(deleteFailure);
		assertEquals(1L, ledgerCount(operationId));
		assertBalance(walletId, "100.0000");
	}

	private String debitAfterBarrier(Long walletId, String operationId, CyclicBarrier start) throws Exception {
		start.await(5, TimeUnit.SECONDS);

		try {
			commandService.debit(walletId, mutation(operationId, "700"));
			return "SUCCEEDED";
		} catch (WalletException exception) {
			return exception.getCode().name();
		}
	}

	private Long createWallet() {
		return commandService.createWallet(unique("create"), new CreateWalletRequest(unique("customer"), "INR"))
				.walletId();
	}

	private static WalletMutationRequest mutation(String operationId, String amount) {
		return new WalletMutationRequest(operationId, amount, "INR");
	}

	private void assertBalance(Long walletId, String expected) {
		BigDecimal actual = jdbcTemplate.queryForObject("SELECT balance FROM wallets WHERE id = ?", BigDecimal.class,
				walletId);
		assertEquals(new BigDecimal(expected), actual);
	}

	private long operationCount(String storedOperationKey) {
		return count("SELECT COUNT(*) FROM wallet_operations WHERE operation_id = ?", storedOperationKey);
	}

	private long ledgerCount(String operationId) {
		return count("SELECT COUNT(*) FROM wallet_ledger WHERE operation_id = ?", operationId);
	}

	private long count(String sql, String value) {
		return jdbcTemplate.queryForObject(sql, Long.class, value);
	}

	private static void assertLedgerTriggerFailure(DataAccessException failure) {
		SQLException sqlException = assertInstanceOf(SQLException.class, failure.getMostSpecificCause());
		assertEquals("45000", sqlException.getSQLState());
	}

	private static String unique(String prefix) {
		return prefix + "-" + UUID.randomUUID();
	}

	private static class InjectedWriteFailure extends RuntimeException {
	}
}
