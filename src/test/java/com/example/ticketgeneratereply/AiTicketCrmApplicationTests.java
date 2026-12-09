package com.example.ticketgeneratereply;

import com.example.ticketgeneratereply.controller.DashboardApiController;
import com.example.ticketgeneratereply.datainit.FileSystemKnowledgeBaseIngestionRunner;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest(properties = {
		"knowledge-base.directory=src/test/resources/knowledge-base",
		"knowledge-base.tenant-id=kb-pipeline-test"
})
class AiTicketCrmApplicationTests {

	@Autowired
	private DashboardApiController dashboardApiController;

	@Autowired
	private FileSystemKnowledgeBaseIngestionRunner ingestionRunner;

	@Autowired
	private JdbcTemplate jdbcTemplate;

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

	@Test
	void filesystemKnowledgeBaseIngestionIsIdempotent() throws Exception {
		ingestionRunner.run(new DefaultApplicationArguments(new String[0]));

		assertEquals(1, countKnowledgeChunks());
		assertEquals(384, jdbcTemplate.queryForObject("""
				SELECT vector_dims(embedding)
				FROM knowledge_embeddings
				WHERE tenant_id = ? AND source_path = 'returns.md' AND chunk_index = 0
				""", Integer.class, "kb-pipeline-test"));

		ingestionRunner.run(new DefaultApplicationArguments(new String[0]));
		assertEquals(1, countKnowledgeChunks());
	}

	private int countKnowledgeChunks() {
		return jdbcTemplate.queryForObject("""
				SELECT COUNT(*)
				FROM knowledge_embeddings
				WHERE tenant_id = ? AND source_path = 'returns.md'
				""", Integer.class, "kb-pipeline-test");
	}
}
