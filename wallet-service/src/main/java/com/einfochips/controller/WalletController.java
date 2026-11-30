package com.einfochips.controller;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.einfochips.dto.CreateWalletRequest;
import com.einfochips.dto.WalletMutationRequest;
import com.einfochips.dto.WalletMutationResponse;
import com.einfochips.dto.WalletResponse;
import com.einfochips.service.WalletCommandService;
import com.einfochips.service.WalletQueryService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/wallets")
public class WalletController {

	private final WalletCommandService commandService;
	private final WalletQueryService queryService;

	@PostMapping
	public ResponseEntity<WalletResponse> createWallet(
			@RequestHeader("Idempotency-Key") @NotBlank @Size(max = 120) String idempotencyKey,
			@Valid @RequestBody CreateWalletRequest request) {

		WalletResponse response = commandService.createWallet(idempotencyKey, request);
		URI location = URI.create("/wallets/" + response.walletId());

		return ResponseEntity.created(location).body(response);

	}

	@GetMapping("/{id}")
	public ResponseEntity<WalletResponse> getWallet(@PathVariable("id") @Positive Long id) {
		return ResponseEntity.ok(queryService.getWallet(id));
	}

	@PostMapping("/{id}/debit")
	public ResponseEntity<WalletMutationResponse> debit(@PathVariable("id") @Positive Long id,
			@Valid @RequestBody WalletMutationRequest request) {
		return ResponseEntity.ok(commandService.debit(id, request));
	}

	@PostMapping("/{id}/credit")
	public ResponseEntity<WalletMutationResponse> credit(@PathVariable("id") @Positive Long id,
			@Valid @RequestBody WalletMutationRequest request) {
		return ResponseEntity.ok(commandService.credit(id, request));
	}

}
