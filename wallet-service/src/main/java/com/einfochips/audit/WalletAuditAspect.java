package com.einfochips.audit;

import java.util.concurrent.TimeUnit;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class WalletAuditAspect {

	private static final Logger LOG = LoggerFactory.getLogger(WalletAuditAspect.class);

	/**
	 * Records how the service call ended and preserves its return value or
	 * exception.
	 */
	@Around(value = "@annotation(auditLog)", argNames = "call,auditLog")
	public Object record(ProceedingJoinPoint call, AuditLog auditLog) throws Throwable {
		long started = System.nanoTime();
		String correlationId = MDC.get("correlationId");

		try {
			Object result = call.proceed();

			LOG.info("action={} outcome=HANDLED correlationId={} durationMs={}", auditLog.value(), correlationId,
					elapsedMillis(started));

			return result;
		} catch (Throwable failure) {
			LOG.warn("action={} outcome=ERROR correlationId={} errorType={} durationMs={}", auditLog.value(),
					correlationId, failure.getClass().getSimpleName(), elapsedMillis(started));

			throw failure;
		}
	}

	private static long elapsedMillis(long started) {
		return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
	}

}
