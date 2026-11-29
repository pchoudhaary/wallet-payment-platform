package com.einfochips.dto;

import com.einfochips.enums.WalletOperationType;

public record WalletMutationResponse(
		    Long walletId,
	        String operationId,
	        WalletOperationType operationType,
	        String currency,
	        String amount,
	        String balanceAfter
		) {
}
