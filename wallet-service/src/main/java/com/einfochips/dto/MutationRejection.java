package com.einfochips.dto;

import com.einfochips.enums.WalletErrorCode;

public record MutationRejection(WalletErrorCode code, String message) {

}
