package com.einfochips.dto;

public record MutationOutcome(WalletMutationResponse response, MutationRejection rejection) {

}
