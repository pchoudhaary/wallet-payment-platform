package com.einfochips.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.einfochips.dto.WalletOperationResponse;
import com.einfochips.service.WalletQueryService;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/internal/wallet-operations")
@RequiredArgsConstructor
public class WalletOperationController {

	private final WalletQueryService queryService;

	@GetMapping("/{operationId}")
	public WalletOperationResponse getOperation(
			@PathVariable("operationId") @NotBlank @Size(max = 120) String operationId) {
		return queryService.getMutationOutcome(operationId);
	}

}
