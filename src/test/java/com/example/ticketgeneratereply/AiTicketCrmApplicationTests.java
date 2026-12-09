package com.example.ticketgeneratereply;

import com.example.ticketgeneratereply.controller.DashboardApiController;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class AiTicketCrmApplicationTests {

	@Autowired
	private DashboardApiController dashboardApiController;

	@Test
	void contextLoads() {
	}

	@Test
	void dashboardTicketIncludesItsAiDraft() {
		TenantContext.setCurrentTenantId("uk-retail-test-ltd");
		try {
			var outageTicket = dashboardApiController.getTickets().stream()
					.filter(ticket -> ticket.subject().equals("Users cannot access the service"))
					.findFirst()
					.orElseThrow();

			assertNotNull(outageTicket.aiDraft());
			assertFalse(outageTicket.aiDraft().isBlank());
		} finally {
			TenantContext.clear();
		}
	}
}
