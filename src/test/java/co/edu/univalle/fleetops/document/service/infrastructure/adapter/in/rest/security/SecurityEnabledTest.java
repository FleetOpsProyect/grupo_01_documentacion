package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import co.edu.univalle.fleetops.document.service.application.port.in.CancelDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.ComplianceUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.CorrectDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.GetDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.ListDocumentsUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.RegisterDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.RenewDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.ValidityCheckUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.ValidityCheckUseCase.ValidityCheckPage;
import co.edu.univalle.fleetops.document.service.domain.exception.ResourceNotFoundException;
import co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.CorrelationIdFilter;
import co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.DocumentController;
import co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.ValidityCheckController;
import co.edu.univalle.fleetops.document.service.infrastructure.config.SecurityConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Seguridad activa de punta a punta en la capa web: descarga del JWKS, firma, claims de Cognito, grupo requerido,
 * respuestas 401/403 en Problem Details, la excepción de {@code GET /documents/validity-check} y lo que queda en el
 * log y en la métrica de cada rechazo (sin el token ni datos personales).
 */
@WebMvcTest(controllers = { DocumentController.class, ValidityCheckController.class },
		properties = "logging.level.co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest"
				+ ".security=DEBUG")
@Import({ SecurityConfiguration.class, SecurityEnabledTest.Metrics.class })
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class SecurityEnabledTest {

	private static final CognitoTestTokens TOKENS = CognitoTestTokens.start();

	private static final UUID DOCUMENT_ID = UUID.fromString("019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f");

	private static final String DOCUMENT_PATH = "/documents/" + DOCUMENT_ID;

	private static final String VALIDITY_CHECK_PATH = "/documents/validity-check";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MeterRegistry meterRegistry;

	@MockitoBean
	private RegisterDocumentUseCase registerDocument;

	@MockitoBean
	private GetDocumentUseCase getDocument;

	@MockitoBean
	private ComplianceUseCase compliance;

	@MockitoBean
	private ListDocumentsUseCase listDocuments;

	@MockitoBean
	private CancelDocumentUseCase cancelDocument;

	@MockitoBean
	private CorrectDocumentUseCase correctDocument;

	@MockitoBean
	private RenewDocumentUseCase renewDocument;

	@MockitoBean
	private ValidityCheckUseCase validityCheck;

	@DynamicPropertySource
	static void security(DynamicPropertyRegistry registry) {
		registry.add("fleetops.security.enabled", () -> "true");
		registry.add("fleetops.security.issuer-uri", TOKENS::issuer);
		registry.add("fleetops.security.token-use", () -> "id");
		registry.add("fleetops.security.client-ids", () -> CognitoTestTokens.CLIENT_ID);
		registry.add("fleetops.security.required-group", () -> "FLEET_ADMIN");
	}

	@AfterAll
	static void stopJwks() {
		TOKENS.stop();
	}

	@Test
	void should_let_a_fleet_admin_through_and_log_who_made_the_request(CapturedOutput output) throws Exception {
		// Arrange
		given(this.getDocument.getById(DOCUMENT_ID)).willThrow(new ResourceNotFoundException("No existe"));

		// Act + Assert: 404 del caso de uso, es decir, la seguridad dejó pasar la petición
		this.mockMvc.perform(get(DOCUMENT_PATH).header(HttpHeaders.AUTHORIZATION, bearer(admin())))
			.andExpect(status().isNotFound());
		verify(this.getDocument).getById(DOCUMENT_ID);
		assertThat(output.getAll()).contains("Token válido", "admin1", "FLEET_ADMIN", "user_sub");
	}

	@Test
	void should_accept_the_token_without_the_bearer_prefix() throws Exception {
		// Arrange
		given(this.getDocument.getById(DOCUMENT_ID)).willThrow(new ResourceNotFoundException("No existe"));

		// Act + Assert
		this.mockMvc.perform(get(DOCUMENT_PATH).header(HttpHeaders.AUTHORIZATION, admin()))
			.andExpect(status().isNotFound());
	}

	@Test
	void should_respond_401_without_token_as_problem_details(CapturedOutput output) throws Exception {
		// Act + Assert
		this.mockMvc.perform(get(DOCUMENT_PATH))
			.andExpect(status().isUnauthorized())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
			.andExpect(header().exists(CorrelationIdFilter.HEADER_NAME))
			.andExpect(jsonPath("$.title").value("No autenticado"))
			.andExpect(jsonPath("$.status").value(401))
			.andExpect(jsonPath("$.instance").value(DOCUMENT_PATH));
		verifyNoInteractions(this.getDocument);
		assertThat(output.getAll()).contains("401", "MISSING_TOKEN", DOCUMENT_PATH);
		assertThat(failures(AuthFailureReason.MISSING_TOKEN)).isPositive();
	}

	@Test
	void should_respond_403_when_the_user_is_not_in_the_required_group(CapturedOutput output) throws Exception {
		// Act + Assert
		this.mockMvc.perform(get(DOCUMENT_PATH).header(HttpHeaders.AUTHORIZATION, bearer(user(List.of("DRIVER")))))
			.andExpect(status().isForbidden())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"insufficient_scope\""))
			.andExpect(jsonPath("$.title").value("Acceso denegado"))
			.andExpect(jsonPath("$.status").value(403));
		verifyNoInteractions(this.getDocument);
		assertThat(output.getAll()).contains("403", "MISSING_GROUP", "DRIVER", "FLEET_ADMIN", "admin1");
		assertThat(failures(AuthFailureReason.MISSING_GROUP)).isPositive();
	}

	@Test
	void should_respond_403_when_the_token_has_no_groups() throws Exception {
		// Act + Assert
		this.mockMvc.perform(get(DOCUMENT_PATH).header(HttpHeaders.AUTHORIZATION, bearer(user(null))))
			.andExpect(status().isForbidden());
	}

	@Test
	void should_log_why_an_expired_token_was_rejected_without_logging_the_token(CapturedOutput output)
			throws Exception {
		// Arrange
		Map<String, Object> claims = TOKENS.idToken(List.of("FLEET_ADMIN"));
		claims.put("iat", Instant.now().minus(Duration.ofHours(2)));
		claims.put("exp", Instant.now().minus(Duration.ofHours(1)));
		String token = TOKENS.sign(claims);

		// Act + Assert
		expectRejected(token, AuthFailureReason.EXPIRED, output);
		assertThat(output.getAll()).contains(CognitoTestTokens.CLIENT_ID, TOKENS.issuer(), CognitoTestTokens.KID)
			.doesNotContain(token)
			.doesNotContain(token.substring(token.lastIndexOf('.') + 1))
			.doesNotContain(CognitoTestTokens.EMAIL);
	}

	@Test
	void should_reject_a_token_from_another_issuer(CapturedOutput output) throws Exception {
		// Arrange
		Map<String, Object> claims = TOKENS.idToken(List.of("FLEET_ADMIN"));
		claims.put("iss", "https://cognito-idp.us-east-1.amazonaws.com/us-east-1_OTRO");

		// Act + Assert
		expectRejected(TOKENS.sign(claims), AuthFailureReason.ISSUER_MISMATCH, output);
	}

	@Test
	void should_reject_an_access_token_when_id_tokens_are_expected(CapturedOutput output) throws Exception {
		// Arrange
		Map<String, Object> claims = TOKENS.idToken(List.of("FLEET_ADMIN"));
		claims.remove("aud");
		claims.put("client_id", CognitoTestTokens.CLIENT_ID);
		claims.put("token_use", "access");

		// Act + Assert
		expectRejected(TOKENS.sign(claims), AuthFailureReason.TOKEN_USE_MISMATCH, output);
	}

	@Test
	void should_reject_a_token_of_another_app_client(CapturedOutput output) throws Exception {
		// Arrange
		Map<String, Object> claims = TOKENS.idToken(List.of("FLEET_ADMIN"));
		claims.put("aud", "otro-app-client");

		// Act + Assert
		expectRejected(TOKENS.sign(claims), AuthFailureReason.CLIENT_MISMATCH, output);
	}

	@Test
	void should_reject_a_token_signed_with_another_key(CapturedOutput output) throws Exception {
		// Arrange: mismo kid, otra clave
		String token = CognitoTestTokens.sign(CognitoTestTokens.newKey(CognitoTestTokens.KID),
				TOKENS.idToken(List.of("FLEET_ADMIN")));

		// Act + Assert
		expectRejected(token, AuthFailureReason.BAD_SIGNATURE, output);
	}

	@Test
	void should_reject_a_token_whose_key_is_not_in_the_pool(CapturedOutput output) throws Exception {
		// Arrange
		String token = CognitoTestTokens.sign(CognitoTestTokens.newKey("otro-kid"),
				TOKENS.idToken(List.of("FLEET_ADMIN")));

		// Act + Assert
		expectRejected(token, AuthFailureReason.UNKNOWN_KID, output);
	}

	@Test
	void should_reject_a_value_that_is_not_a_jwt(CapturedOutput output) throws Exception {
		// Act + Assert
		expectRejected("abc.def.ghi", AuthFailureReason.MALFORMED_TOKEN, output);
	}

	@Test
	void should_reject_a_malformed_authorization_header(CapturedOutput output) throws Exception {
		// Act + Assert
		this.mockMvc.perform(get(DOCUMENT_PATH).header(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz"))
			.andExpect(status().isUnauthorized())
			.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_request\""));
		assertThat(output.getAll()).contains(AuthFailureReason.MALFORMED_HEADER.name());
	}

	@Test
	void should_not_ask_for_a_token_on_the_validity_check() throws Exception {
		// Arrange
		given(this.validityCheck.check(any())).willReturn(new ValidityCheckPage(0, 20, 0, 0, List.of()));

		// Act + Assert
		this.mockMvc.perform(validityCheck()).andExpect(status().isOk());
	}

	@Test
	void should_ignore_even_an_invalid_token_on_the_validity_check() throws Exception {
		// Arrange
		given(this.validityCheck.check(any())).willReturn(new ValidityCheckPage(0, 20, 0, 0, List.of()));

		// Act + Assert: el token ni se lee; basta el secreto del API Gateway que valida Caddy
		this.mockMvc.perform(validityCheck().header(HttpHeaders.AUTHORIZATION, "Bearer basura"))
			.andExpect(status().isOk());
		verify(this.validityCheck).check(any());
	}

	private void expectRejected(String token, AuthFailureReason reason, CapturedOutput output) throws Exception {
		ResultActions result = this.mockMvc.perform(get(DOCUMENT_PATH).header(HttpHeaders.AUTHORIZATION,
				bearer(token)));
		result.andExpect(status().isUnauthorized())
			.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\""))
			.andExpect(jsonPath("$.title").value("No autenticado"));
		verifyNoInteractions(this.getDocument);
		assertThat(output.getAll()).contains("401", reason.name());
		assertThat(failures(reason)).isPositive();
	}

	private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder validityCheck() {
		return get(VALIDITY_CHECK_PATH).param("owner_type", "VEHICLE").param("valid_until", "2026-12-31");
	}

	private double failures(AuthFailureReason reason) {
		return this.meterRegistry.get(SecurityFailureHandler.METRIC).tag("reason", reason.name()).counter().count();
	}

	private static String admin() {
		return user(List.of("FLEET_ADMIN"));
	}

	private static String user(List<String> groups) {
		return TOKENS.sign(TOKENS.idToken(groups));
	}

	private static String bearer(String token) {
		return "Bearer " + token;
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Metrics {

		@Bean
		MeterRegistry meterRegistry() {
			return new SimpleMeterRegistry();
		}

	}

}
