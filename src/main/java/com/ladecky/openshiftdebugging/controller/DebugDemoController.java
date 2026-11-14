package com.ladecky.openshiftdebugging.controller;

import com.ladecky.openshiftdebugging.model.OrderQuoteResponse;
import com.ladecky.openshiftdebugging.service.OrderPricingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class DebugDemoController {

	private static final Logger log = LoggerFactory.getLogger(DebugDemoController.class);

	private final OrderPricingService orderPricingService;

	public DebugDemoController(OrderPricingService orderPricingService) {
		this.orderPricingService = orderPricingService;
	}

	/**
	 * Returns pod, JVM, and JDWP debugger status so the audience can verify
	 * the app is running Java 25 in OpenShift with JDWP listening on port 5005.
	 */
	@GetMapping("/debug/info")
	public Map<String, Object> debugInfo() {
		List<String> jvmArgs = ManagementFactory.getRuntimeMXBean().getInputArguments();
		boolean jdwpEnabled = jvmArgs.stream().anyMatch(arg -> arg.contains("jdwp"));

		Map<String, Object> info = new LinkedHashMap<>();
		info.put("application", "openshift-debugging");
		info.put("podHostname", System.getenv().getOrDefault("HOSTNAME", "local-dev"));
		info.put("javaVersion", Runtime.version().toString());
		info.put("javaVendor", System.getProperty("java.vendor"));
		info.put("pid", ProcessHandle.current().pid());
		info.put("jdwpEnabled", jdwpEnabled);
		info.put("jvmArguments", jvmArgs);
		info.put("javaToolOptions", System.getenv().getOrDefault("JAVA_TOOL_OPTIONS", "<not set>"));
		info.put("timestamp", Instant.now());
		return info;
	}

	/**
	 * Example request:
	 * GET /api/orders/quote?item=laptop&quantity=2&unitPrice=1200&discountPercent=15
	 */
	@GetMapping("/orders/quote")
	public OrderQuoteResponse getQuote(
			@RequestParam(defaultValue = "laptop") String item,
			@RequestParam(defaultValue = "2") int quantity,
			@RequestParam(defaultValue = "1200.0") double unitPrice,
			@RequestParam(defaultValue = "15") int discountPercent
	) {
		return orderPricingService.calculateQuote(item, quantity, unitPrice, discountPercent);
	}

	/**
	 * Simulates a multi-step slow operation where you can pause the thread or
	 * set a conditional breakpoint (e.g., `step == 3`) in the remote debugger.
	 */
	@GetMapping("/debug/slow")
	public Map<String, Object> simulateSlowWork(
			@RequestParam(defaultValue = "5") int steps,
			@RequestParam(defaultValue = "500") long delayMs
	) throws InterruptedException {
		long start = System.currentTimeMillis();
		for (int step = 1; step <= steps; step++) {
			log.info("Processing step {}/{} on pod {}", step, steps,
					System.getenv().getOrDefault("HOSTNAME", "local-dev"));
			Thread.sleep(delayMs);
		}
		long elapsedMs = System.currentTimeMillis() - start;

		Map<String, Object> result = new LinkedHashMap<>();
		result.put("completedSteps", steps);
		result.put("elapsedMs", elapsedMs);
		result.put("podHostname", System.getenv().getOrDefault("HOSTNAME", "local-dev"));
		result.put("thread", Thread.currentThread().getName());
		return result;
	}
}
