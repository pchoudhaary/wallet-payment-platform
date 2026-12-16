package com.einfochips.kafka;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;

import com.einfochips.dto.CreditResult;
import com.einfochips.service.PaymentCreditResultService;

import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "payment.kafka", name = "enabled", havingValue = "true")
public class CreditResultListener {

	private final ObjectMapper json;
	private final Validator validator;
	private final PaymentCreditResultService results;

	/** Parses and validates a result before opening the database transaction. */
	@KafkaListener(topics = "${payment.kafka.topics.credit-result}")
	public void receive(@Payload(required = false) String payload) {
		if (payload == null || payload.isBlank()) {
			throw new IllegalArgumentException("Wallet credit result is empty");
		}

		CreditResult result;
		try {
			result = json.readValue(payload, CreditResult.class);
		} catch (JacksonException failure) {
			throw new IllegalArgumentException("Invalid Wallet credit result JSON", failure);
		}

		if (result == null || !validator.validate(result).isEmpty()
				|| !Integer.valueOf(1).equals(result.schemaVersion())) {
			throw new IllegalArgumentException("Invalid Wallet credit result fields or version");
		}

		results.accept(result);
	}

}
