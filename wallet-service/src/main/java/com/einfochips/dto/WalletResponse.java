package com.einfochips.dto;

import com.einfochips.enums.WalletStatus;

public record WalletResponse(
Long walletId, String currency, String balance, WalletStatus status) {
}
