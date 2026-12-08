package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import co.edu.univalle.fleetops.document.service.domain.exception.ResourceNotFoundException;
import co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.DocumentController;
import co.edu.univalle.fleetops.document.service.infrastructure.config.SecurityConfiguration;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Con {@code SECURITY_ENABLED=false} no se pide token ni se valida el que llegue, y no hace falta configurar Cognito.
 */
@WebMvcTest(controllers = DocumentController.class, properties = { "fleetops.security.enabled=false",
		"fleetops.security.issuer-uri=", "fleetops.security.client-ids=" })
@Import(SecurityConfiguration.class)
@ActiveProfiles("test")
class SecurityDisabledTest extends DocumentControllerMocks {

	@Autowired
	private MockMvc mockMvc;

	@BeforeEach
	void documentNotFound() {
		given(this.getDocument.getById(any())).willThrow(new ResourceNotFoundException("No existe"));
	}

	@Test
	void should_not_ask_for_a_token() throws Exception {
		this.mockMvc.perform(get("/documents/" + UUID.randomUUID())).andExpect(status().isNotFound());
	}

	@Test
	void should_ignore_whatever_comes_in_the_authorization_header() throws Exception {
		this.mockMvc.perform(get("/documents/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, "basura"))
			.andExpect(status().isNotFound());
	}

}
