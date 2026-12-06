package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Con {@code OPENAPI_ENABLED=false} (que {@code application.yaml} traduce a estas dos propiedades) no se publica ni la
 * interfaz ni el contrato, y la configuración de OpenAPI ni siquiera se crea. Es la forma de no ofrecer «Try it out»
 * en un ambiente expuesto, mientras la API no tenga autenticación.
 */
@SpringBootTest(properties = { "springdoc.api-docs.enabled=false", "springdoc.swagger-ui.enabled=false" })
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiDisabledTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ApplicationContext context;

	@Test
	void should_not_publish_the_contract_or_the_interface() throws Exception {
		// Act + Assert
		this.mockMvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
		this.mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
	}

	@Test
	void should_not_create_the_openapi_configuration() {
		// Act + Assert
		assertThat(this.context.containsBean("documentsOpenApi")).isFalse();
		assertThat(this.context.containsBean("documentsOpenApiCustomizer")).isFalse();
	}

}
