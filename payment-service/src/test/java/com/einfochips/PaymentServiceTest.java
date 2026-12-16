package com.einfochips;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

import com.einfochips.dto.PaymentRequest;
import com.einfochips.dto.PaymentResponse;
import com.einfochips.entity.Payment;
import com.einfochips.enums.PaymentStatus;
import com.einfochips.repo.PaymentRepository;
import com.einfochips.service.PaymentService;
import com.einfochips.service.PaymentWriter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

public class PaymentServiceTest {

    private static final String KEY = "transfer-001";
    private static final String CORRELATION_ID = "test-request-001";

    private PaymentRepository payments;
    private PaymentWriter writer;
    private PaymentService service;
	
    @BeforeEach
    void setUp() {
        payments = mock(PaymentRepository.class);
        writer = mock(PaymentWriter.class);
        service = new PaymentService(payments, writer);
    }
    
    /** The same amount with a different decimal format reuses the original payment. */
    @Test
    void replaysEquivalentAmountWithoutWritingAnotherPayment() {
        PaymentRequest original = request("300");
        PaymentResponse initiated = new PaymentResponse(42L, PaymentStatus.INITIATED, null);

        when(payments.findByIdempotencyKey(KEY)).thenReturn(Optional.empty());
        when(writer.insert(eq(KEY), anyString(), eq(original),
                eq(new BigDecimal("300.0000")), eq(CORRELATION_ID)))
                .thenReturn(initiated);

        service.create(KEY, original, CORRELATION_ID);

        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(writer).insert(eq(KEY), hash.capture(), eq(original),
                eq(new BigDecimal("300.0000")), eq(CORRELATION_ID));

        Payment saved = mock(Payment.class);
        when(saved.getId()).thenReturn(42L);
        when(saved.getRequestHash()).thenReturn(hash.getValue());
        when(saved.getStatus()).thenReturn(PaymentStatus.COMPLETED);
        when(payments.findByIdempotencyKey(KEY)).thenReturn(Optional.of(saved));

        PaymentResponse replay = service.create(KEY, request("300.0000"), "test-replay");

        assertEquals(42L, replay.paymentId());
        assertEquals(PaymentStatus.COMPLETED, replay.status());
        verifyNoMoreInteractions(writer);
    }

    /** A key already tied to a different request returns HTTP 409. */
    @Test
    void rejectsKeyUsedForDifferentRequest() {
        Payment saved = mock(Payment.class);
        when(saved.getRequestHash()).thenReturn("hash-of-a-different-request");
        when(payments.findByIdempotencyKey(KEY)).thenReturn(Optional.of(saved));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.create(KEY, request("301"), CORRELATION_ID));

        assertEquals(org.springframework.http.HttpStatus.CONFLICT, error.getStatusCode());
        verifyNoInteractions(writer);
    }
   

    private static PaymentRequest request(String amount) {
        return new PaymentRequest(101L, 202L, amount, "INR");
    }
    
	
}
