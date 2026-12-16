package com.einfochips.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.einfochips.dto.DebitRequest;
import com.einfochips.dto.OperationResponse;
import com.einfochips.dto.Outcome;
import com.einfochips.enums.State;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;

@Component
public class WalletClient {

	private static final String CORRELATION_HEADER = "X-Correlation-Id";

	private final RestClient http;

	public WalletClient(RestClient.Builder builder, @Value("${payment.wallet.base-url}") String baseUrl) {
		this.http = builder.baseUrl(baseUrl).build();
	}

	 /** Debits the sender using the operation ID saved by the Saga. */
    @CircuitBreaker(name = "wallet")
    public Outcome debit(Long walletId, DebitRequest request, String correlationId) {
        int status = http.post()
                .uri("/wallets/{id}/debit", walletId)
                .header(CORRELATION_HEADER, correlationId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toBodilessEntity()
                .getStatusCode()
                .value();

        if (status != HttpStatus.OK.value()) {
            throw new RestClientException("Unexpected Wallet debit status: " + status);
        }

        return new Outcome(State.SUCCEEDED, null);
    }

    /** Reads Wallet's saved operation outcome without changing the balance. */
    @CircuitBreaker(name = "wallet")
    public Outcome lookup(String operationId, String correlationId) {
        OperationResponse response;

        try {
            response = http.get()
                    .uri("/internal/wallet-operations/{operationId}", operationId)
                    .header(CORRELATION_HEADER, correlationId)
                    .retrieve()
                    .body(OperationResponse.class);
        } catch (HttpClientErrorException.NotFound failure) {
            return new Outcome(State.NOT_FOUND, null);
        }

        if (response == null || !operationId.equals(response.operationId())) {
            throw new RestClientException("Wallet returned an invalid operation response");
        }

        String result = response.result();

        if ("SUCCEEDED".equals(result)) {
            return new Outcome(State.SUCCEEDED, null);
        }
        if ("REJECTED".equals(result)) {
            return new Outcome(State.REJECTED, response.reasonCode());
        }

        throw new RestClientException("Wallet returned an unsupported operation result");
    }
}
