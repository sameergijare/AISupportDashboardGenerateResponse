package com.example.ticketgeneratereply;

import com.example.ticketgeneratereply.controller.DashboardApiController;
import com.example.ticketgeneratereply.datainit.FileSystemKnowledgeBaseIngestionRunner;
import com.example.ticketgeneratereply.db.LocalAccount;
import com.example.ticketgeneratereply.security.AccountProvisioningService;
import com.example.ticketgeneratereply.security.TenantAccessService;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
		"knowledge-base.tenants.kb-pipeline-test=src/test/resources/knowledge-base",
		"knowledge-base.tenants.kb-pipeline-other=src/test/resources/knowledge-base-other"
})
class AiTicketCrmApplicationTests {

	@Autowired
	private DashboardApiController dashboardApiController;

	@Autowired
	private FileSystemKnowledgeBaseIngestionRunner ingestionRunner;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TenantAccessService tenantAccessService;

	@Autowired
	private AccountProvisioningService accountProvisioningService;

	@Autowired
	private TenantFilter tenantFilter;

	@Autowired
	private UserDetailsService userDetailsService;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private AuthenticationConfiguration authenticationConfiguration;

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

		assertEquals(1, countKnowledgeChunks("kb-pipeline-test"));
		assertEquals(1, countKnowledgeChunks("kb-pipeline-other"));
		assertEquals(384, jdbcTemplate.queryForObject("""
				SELECT vector_dims(embedding)
				FROM knowledge_embeddings
				WHERE tenant_id = ? AND source_path = 'returns.md' AND chunk_index = 0
				""", Integer.class, "kb-pipeline-test"));

		ingestionRunner.run(new DefaultApplicationArguments(new String[0]));
		assertEquals(1, countKnowledgeChunks("kb-pipeline-test"));
		assertEquals(1, countKnowledgeChunks("kb-pipeline-other"));
	}

	@Test
	void authenticatedAccountCanOnlyUseConfiguredTenants() {
		assertEquals(List.of("uk-retail-test-ltd"),
				tenantAccessService.getAuthorizedTenants("javainuse"));
		assertFalse(tenantAccessService.hasAccess("javainuse", "another-tenant"));
	}

	@Test
	@Transactional
	void additionalConfiguredAccountCanAuthenticateWithItsTenantBinding() throws Exception {
		accountProvisioningService.createSupportAccount(
				"second-agent", "test-password-long-enough", List.of("secondary-tenant"));
		var secondAgent = userDetailsService.loadUserByUsername("second-agent");

		assertTrue(passwordEncoder.matches("test-password-long-enough", secondAgent.getPassword()));
		assertEquals(List.of("secondary-tenant"),
				tenantAccessService.getAuthorizedTenants(secondAgent.getUsername()));
		assertTrue(tenantAccessService.hasAccess(secondAgent.getUsername(), "secondary-tenant"));
		AuthenticationManager authenticationManager = authenticationConfiguration.getAuthenticationManager();
		var authenticated = authenticationManager.authenticate(
				new UsernamePasswordAuthenticationToken("second-agent", "test-password-long-enough"));
		assertTrue(authenticated.isAuthenticated());
		assertThrows(BadCredentialsException.class, () -> authenticationManager.authenticate(
				new UsernamePasswordAuthenticationToken("second-agent", "incorrect-password")));

		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/dashboard/tickets");
		request.addHeader("X-Tenant-ID", "secondary-tenant");
		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicBoolean chainInvoked = new AtomicBoolean();
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken("second-agent", "ignored", List.of()));
		try {
			tenantFilter.doFilter(request, response, (req, res) -> chainInvoked.set(true));

			assertTrue(chainInvoked.get());
			assertEquals(200, response.getStatus());
		} finally {
			SecurityContextHolder.clearContext();
		}
	}

	@Test
	@Transactional
	void bootstrapAdminCanCreateTenantAdminWhoCanOnlyCreateSupportForTheirTenant() {
		var tenantAdmin = accountProvisioningService.createManagedAccount(
				"javainuse", "acme-tenant-manager", "tenant-admin-password-long",
				LocalAccount.Role.TENANT_ADMIN, List.of("acme-saas"));

		assertEquals("TENANT_ADMIN", tenantAdmin.role());
		assertEquals(List.of("acme-saas"), tenantAdmin.tenantIds());
		assertTrue(userDetailsService.loadUserByUsername("acme-tenant-manager").getAuthorities().stream()
				.anyMatch(authority -> authority.getAuthority().equals("ROLE_TENANT_ADMIN")));

		var supportAccount = accountProvisioningService.createManagedAccount(
				"acme-tenant-manager", "acme-support-agent", "support-password-long",
				LocalAccount.Role.SUPPORT, List.of("acme-saas"));
		assertEquals(List.of("acme-saas"), supportAccount.tenantIds());
		assertEquals("TENANT_ADMIN",
				accountProvisioningService.getAccountManagementView("acme-tenant-manager").role());
		var managerView = accountProvisioningService.getAccountManagementView("acme-tenant-manager");
		assertTrue(managerView.accounts().stream()
				.anyMatch(account -> account.username().equals("acme-support-agent")));
		assertFalse(managerView.accounts().stream()
				.anyMatch(account -> account.username().equals("javainuse")));

		assertThrows(IllegalArgumentException.class, () -> accountProvisioningService.createManagedAccount(
				"acme-tenant-manager", "other-tenant-agent", "support-password-long",
				LocalAccount.Role.SUPPORT, List.of("another-tenant")));
		assertThrows(IllegalArgumentException.class, () -> accountProvisioningService.createManagedAccount(
				"acme-tenant-manager", "second-tenant-manager", "tenant-admin-password-long",
				LocalAccount.Role.TENANT_ADMIN, List.of("acme-saas")));
		assertThrows(IllegalArgumentException.class, () -> accountProvisioningService.createManagedAccount(
				"acme-support-agent", "nested-agent", "support-password-long",
				LocalAccount.Role.SUPPORT, List.of("acme-saas")));
		assertThrows(IllegalArgumentException.class,
				() -> accountProvisioningService.getAccountManagementView("acme-support-agent"));
	}

	@Test
	@Transactional
	void replacingAccountTenantAccessRevokesRemovedTenants() {
		accountProvisioningService.createSupportAccount(
				"tenant-admin-test", "test-password-long-enough",
				List.of("old-tenant", "retained-tenant"));

		var updatedAccount = accountProvisioningService.replaceTenantAccess(
				"tenant-admin-test", List.of("retained-tenant", "new-tenant"));

		assertEquals(List.of("new-tenant", "retained-tenant"), updatedAccount.tenantIds());
		assertFalse(tenantAccessService.hasAccess("tenant-admin-test", "old-tenant"));
		assertTrue(tenantAccessService.hasAccess("tenant-admin-test", "new-tenant"));
	}

	@Test
	void tenantFilterRejectsUnassignedTenant() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/dashboard/tickets");
		request.addHeader("X-Tenant-ID", "another-tenant");
		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicBoolean chainInvoked = new AtomicBoolean();
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken("javainuse", "ignored", List.of()));
		try {
			tenantFilter.doFilter(request, response, (req, res) -> chainInvoked.set(true));

			assertEquals(403, response.getStatus());
			assertFalse(chainInvoked.get());
			assertTrue(response.getContentAsString().contains("javainuse"));
			assertTrue(response.getContentAsString().contains("uk-retail-test-ltd"));
		} finally {
			SecurityContextHolder.clearContext();
		}
	}

	private int countKnowledgeChunks(String tenantId) {
		return jdbcTemplate.queryForObject("""
				SELECT COUNT(*)
				FROM knowledge_embeddings
				WHERE tenant_id = ?
				""", Integer.class, tenantId);
	}
}
