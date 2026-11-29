package com.einfochips.exception;

import java.util.Objects;

import com.einfochips.enums.WalletErrorCode;

import lombok.Getter;

@Getter
public class WalletException extends RuntimeException {

	private final WalletErrorCode code;

	public WalletException(WalletErrorCode code, String message) {
		super(message);
		this.code = Objects.requireNonNull(code, "code");
	}

}
