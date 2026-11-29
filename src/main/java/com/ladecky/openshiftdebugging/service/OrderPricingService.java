package com.ladecky.openshiftdebugging.service;

import com.ladecky.openshiftdebugging.model.OrderQuoteResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class OrderPricingService {

	private static final Logger log = LoggerFactory.getLogger(OrderPricingService.class);

	/**
	 * Calculates an order quote.
	 * <p>
	 * DEMO TIP FOR REMOTE DEBUGGING:
	 * Set a breakpoint on the `discountRatio` calculation below.
	 * Because `discountPercent / 100` uses integer division, any discount < 100
	 * evaluates to 0.0! While paused at the breakpoint in OpenShift, inspect
	 * `discountRatio` and use IntelliJ's "Set Value..." (F2) to change it to
	 * `discountPercent / 100.0` in-flight.
	 */
	public OrderQuoteResponse calculateQuote(String item, int quantity, double unitPrice, int discountPercent) {
		String podName = System.getenv().getOrDefault("HOSTNAME", "local-dev");
		String threadName = Thread.currentThread().getName();

		double subtotal = quantity * unitPrice;

		// Intentional bug for remote debugging demo: integer division truncates 15 / 100 to 0!
		double discountRatio = (double) discountPercent / 100;
		double discountAmount = subtotal * discountRatio;
		double finalTotal = subtotal - discountAmount;

		log.info("Calculated quote on pod={} thread={}: item={}, qty={}, subtotal={}, discountAmount={}, finalTotal={}",
				podName, threadName, item, quantity, subtotal, discountAmount, finalTotal);

		return new OrderQuoteResponse(
				item,
				quantity,
				unitPrice,
				discountPercent,
				subtotal,
				discountAmount,
				finalTotal,
				podName,
				threadName,
				Instant.now()
		);
	}
}
