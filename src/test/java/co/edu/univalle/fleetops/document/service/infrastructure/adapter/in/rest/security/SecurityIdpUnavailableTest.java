package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security;

import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.DocumentController;
import co.edu.univalle.fleetops.document.service.infrastructure.config.SecurityConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Si el JWKS de Cognito no responde, el servicio contesta 503 (no 401 ni 500) y deja un ERROR con la URL consultada.
 */
@WebMvcTest(controllers = DocumentController.class)
@Import(SecurityConfiguration.class)
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class SecurityIdpUnavailableTest extends DocumentControllerMocks {

	private static final CognitoTestTokens TOKENS = CognitoTestTokens.start();

	/** Emisor del token, pero el servicio busca las claves en un puerto donde nadie escucha. */
	private static final String UNREACHABLE_ISSUER = "http://localhost:9" + CognitoTestTokens.POOL_PATH;

	@Autowired
	private MockMvc mockMvc;

	@DynamicPropertySource
	static void security(DynamicPropertyRegistry registry) {
		registry.add("fleetops.security.enabled", () -> "true");
		registry.add("fleetops.security.issuer-uri", () -> UNREACHABLE_ISSUER);
		registry.add("fleetops.security.client-ids", () -> CognitoTestTokens.CLIENT_ID);
	}

	@AfterAll
	static void stopJwks() {
		TOKENS.stop();
	}

	@Test
	void should_respond_503_when_the_jwks_cannot_be_downloaded(CapturedOutput output) throws Exception {
		// Arrange
		var claims = TOKENS.idToken(List.of("FLEET_ADMIN"));
		claims.put("iss", UNREACHABLE_ISSUER);

		// Act + Assert
		this.mockMvc.perform(get("/documents").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKENS.sign(claims)))
			.andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.title").value("Servicio no disponible"));
		verifyNoInteractions(this.listDocuments);
		assertThat(output.getAll()).contains("\"level\":\"ERROR\"", AuthFailureReason.IDP_UNAVAILABLE.name(),
				UNREACHABLE_ISSUER + "/.well-known/jwks.json");
	}

}
