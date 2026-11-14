package com.ladecky.openshiftdebugging.model;

import java.time.Instant;

public record OrderQuoteResponse(
		String item,
		int quantity,
		double unitPrice,
		int discountPercent,
		double subtotal,
		double discountAmount,
		double finalTotal,
		String podName,
		String threadName,
		Instant calculatedAt
) {
}
