package com.einfochips.dto;

/** Holds the result Wallet already saved for this operation. */
public record OperationResponse(String operationId, String result, String reasonCode) {

}
