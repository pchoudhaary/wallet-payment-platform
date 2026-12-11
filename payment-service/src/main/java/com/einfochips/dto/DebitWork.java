package com.einfochips.dto;

/** Holds the debit details and shows which worker owns the step. */
public record DebitWork(Long paymentId, Long stepId, Long walletId, DebitRequest request, String correlationId,
		String leaseOwner, int attempts

) {

}
