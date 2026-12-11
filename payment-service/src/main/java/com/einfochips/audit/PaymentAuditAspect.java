package com.einfochips.audit;

import java.util.concurrent.TimeUnit;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

import com.einfochips.dto.CreditResult;
import com.einfochips.dto.DebitWork;
import com.einfochips.dto.PaymentResponse;
import com.einfochips.filter.CorrelationIdFilter;

@Aspect
@Component
public class PaymentAuditAspect {

	private static final Logger LOG = LoggerFactory.getLogger(PaymentAuditAspect.class);

	/** Logs the outcome of an annotated operation and preserves its result. */
	@Around(value = "@annotation(auditLog)", argNames = "call,auditLog")
	public Object record(ProceedingJoinPoint call, AuditLog auditLog) throws Throwable {
		long started = System.nanoTime();
		String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
		Long paymentId = null;

		Object[] args = call.getArgs();
		if (args.length > 0 && args[0] instanceof DebitWork work) {
			paymentId = work.paymentId();
			correlationId = work.correlationId();
		} else if (args.length > 0 && args[0] instanceof CreditResult result) {
			paymentId = result.paymentId();
		}

		try {
			Object response = call.proceed();
			String outcome = "HANDLED";

			if (response instanceof PaymentResponse payment) {
				paymentId = payment.paymentId();
				outcome = "ACCEPTED";
			}

			LOG.info("action={} outcome={} paymentId={} correlationId={} durationMs={}", auditLog.value(), outcome,
					paymentId, correlationId, elapsedMillis(started));

			return response;
		} catch (Throwable failure) {
			LOG.warn("action={} outcome=ERROR paymentId={} correlationId={} errorType={} durationMs={}",
					auditLog.value(), paymentId, correlationId, failure.getClass().getSimpleName(),
					elapsedMillis(started));

			throw failure;
		}
	}

	private static long elapsedMillis(long started) {
		return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
	}

}
