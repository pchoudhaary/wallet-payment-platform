package com.einfochips.dto;

import com.einfochips.enums.WalletOperationResult;
import com.einfochips.enums.WalletOperationType;

public record WalletOperationResponse(
		Long walletId,
        String operationId,
        WalletOperationType operationType,
        WalletOperationResult result,
        String reasonCode) {
}
