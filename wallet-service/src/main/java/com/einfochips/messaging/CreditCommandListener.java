package com.einfochips.messaging;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.einfochips.dto.CreditCommand;
import com.einfochips.dto.WalletMutationRequest;
import com.einfochips.service.WalletCreditCommandService;

import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "wallet.kafka.enabled", havingValue = "true")
public class CreditCommandListener {

	private final ObjectMapper objectMapper;
	private final Validator validator;
	private final WalletCreditCommandService creditCommands;

	// Validates a credit command before the service opens a database transaction.
	@KafkaListener(topics = "wallet.credit.requested")
	public void receive(ConsumerRecord<String, String> record) {
		CreditCommand command = readCommand(record.value());
		if (command == null || !validator.validate(command).isEmpty()) {
			throw new IllegalArgumentException("Invalid credit command");
		}

		WalletMutationRequest request = command.toWalletRequest();
		if (!validator.validate(request).isEmpty()) {
			throw new IllegalArgumentException("Invalid credit amount, currency, or operation ID");
		}

		if (!Long.toString(command.destinationWalletId()).equals(record.key())) {
			throw new IllegalArgumentException("Kafka key must be the destination wallet ID");
		}

		creditCommands.handle(command, request);
	}

	// Routes unreadable JSON through the listener's permanent-error handling.
	private CreditCommand readCommand(String payload) {
		if (payload == null) {
			throw new IllegalArgumentException("Credit command payload is missing");
		}

		try {
			return objectMapper.readValue(payload, CreditCommand.class);
		} catch (JacksonException exception) {
			throw new IllegalArgumentException("Invalid credit command JSON", exception);
		}
	}

}
