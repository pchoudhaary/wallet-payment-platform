package com.einfochips;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

import com.einfochips.dto.CreateWalletRequest;
import com.einfochips.dto.WalletMutationRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

class WalletMutationRequestTest {

	@Test
	void acceptsRecognizedCurrencyAndValidAmount() {
		try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
			Validator validator = factory.getValidator();

			assertTrue(validator.validate(new CreateWalletRequest("customer-1", "INR")).isEmpty());
			assertTrue(validator.validate(new WalletMutationRequest("debit-1", "700.0000", "INR")).isEmpty());
		}
	}

	@Test
	void rejectsUnknownCurrencyAtTheDtoBoundary() {
		try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
			Validator validator = factory.getValidator();

			// ZZZ has the right format but isn't a recognized currency.
			assertFalse(validator.validateProperty(new CreateWalletRequest("customer-1", "ZZZ"), "currency").isEmpty());
			assertFalse(validator.validateProperty(new WalletMutationRequest("debit-1", "700", "inr"), "currency")
					.isEmpty());
		}
	}

	@Test
	void rejectsZeroAndAmountsWithTooManyDecimalPlaces() {
		try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
			Validator validator = factory.getValidator();

			assertFalse(
					validator.validateProperty(new WalletMutationRequest("debit-1", "0", "INR"), "amount").isEmpty());
			assertFalse(validator.validateProperty(new WalletMutationRequest("debit-1", "1.00001", "INR"), "amount")
					.isEmpty());
		}
	}

}
