package com.ladecky.openshiftdebugging;

import com.ladecky.openshiftdebugging.model.OrderQuoteResponse;
import com.ladecky.openshiftdebugging.service.OrderPricingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class OpenshiftDebuggingApplicationTests {

	@Autowired
	private OrderPricingService orderPricingService;

	@Test
	void contextLoadsAndQuoteCalculatesSubtotal() {
		OrderQuoteResponse response = orderPricingService.calculateQuote("laptop", 2, 1200.0, 15);
		assertNotNull(response);
		assertEquals(2400.0, response.subtotal());
	}
}
