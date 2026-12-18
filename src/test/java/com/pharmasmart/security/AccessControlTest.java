package com.pharmasmart.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pharmasmart.service.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Role-based access and CSRF, exercised through the real filter chain. */
class AccessControlTest extends AbstractIntegrationTest {

	@Autowired
	WebApplicationContext context;
	MockMvc mvc;

	@BeforeEach
	void setUp() {
		mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
	}

	@Test
	void anonymousUsersAreSentToTheLoginPage() throws Exception {
		mvc.perform(get("/")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("**/login"));
		mvc.perform(get("/api/medicines/search").param("q", "para")).andExpect(status().is3xxRedirection());
	}

	@Test
	void cashierCannotReachAdminOrStockPages() throws Exception {
		var cashier = user("c@x.in").roles("CASHIER");
		mvc.perform(get("/users").with(cashier)).andExpect(status().isForbidden());
		mvc.perform(get("/audit").with(cashier)).andExpect(status().isForbidden());
		mvc.perform(get("/purchases").with(cashier)).andExpect(status().isForbidden());
		mvc.perform(get("/compliance").with(cashier)).andExpect(status().isForbidden());
		mvc.perform(get("/reports").with(cashier)).andExpect(status().isForbidden());
		mvc.perform(get("/sales/new").with(cashier)).andExpect(status().isOk());
	}

	@Test
	void inventoryManagerCannotSellOrSeePrescriptions() throws Exception {
		var inv = user("i@x.in").roles("INVENTORY_MANAGER");
		mvc.perform(get("/prescriptions").with(inv)).andExpect(status().isForbidden());
		mvc.perform(get("/sales/new").with(inv)).andExpect(status().isForbidden());
		mvc.perform(get("/purchases").with(inv)).andExpect(status().isOk());
	}

	@Test
	void sensitiveReportsAreOwnerOnly() throws Exception {
		var inv = user("i@x.in").roles("INVENTORY_MANAGER");
		mvc.perform(get("/reports/profit/view").with(inv)).andExpect(status().isForbidden());
		mvc.perform(get("/reports/inventory/view").with(inv)).andExpect(status().isOk());
		mvc.perform(get("/reports/profit/view").with(user("a@x.in").roles("ADMIN"))).andExpect(status().isOk());
	}

	@Test
	void postsWithoutACsrfTokenAreRejected() throws Exception {
		var admin = user("a@x.in").roles("ADMIN");
		mvc.perform(post("/medicines/1/toggle").with(admin)).andExpect(status().isForbidden());
		mvc.perform(post("/notifications/read-all").with(admin).with(csrf())).andExpect(status().is3xxRedirection());
	}
}