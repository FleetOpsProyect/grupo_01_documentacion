package co.edu.univalle.fleetops.document.service.infrastructure.config;

import java.net.URI;
import java.util.List;

import org.junit.jupiter.api.Test;

import co.edu.univalle.fleetops.document.service.infrastructure.config.ApiSecurityProperties.TokenUse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class ApiSecurityPropertiesTest {

	private static final String ISSUER = "https://cognito-idp.us-east-1.amazonaws.com/us-east-1_TEST";

	@Test
	void should_normalize_issuer_and_client_ids() {
		// Act
		ApiSecurityProperties properties = new ApiSecurityProperties(true, ISSUER + "/", TokenUse.ID,
				List.of(" a ", "a", "", "b"), "FLEET_ADMIN");

		// Assert
		assertThat(properties.issuerUri()).isEqualTo(ISSUER);
		assertThat(properties.clientIds()).containsExactly("a", "b");
		assertThat(properties.jwkSetUri()).isEqualTo(URI.create(ISSUER + "/.well-known/jwks.json"));
	}

	@Test
	void should_explain_what_is_missing_when_enabled() {
		assertThatIllegalArgumentException()
			.isThrownBy(() -> new ApiSecurityProperties(true, null, TokenUse.ID, List.of("a"), "FLEET_ADMIN"))
			.withMessageContaining("COGNITO_ISSUER_URI")
			.withMessageContaining("SECURITY_ENABLED=false");
		assertThatIllegalArgumentException()
			.isThrownBy(() -> new ApiSecurityProperties(true, "us-east-1_TEST", TokenUse.ID, List.of("a"), "G"))
			.withMessageContaining("URL absoluta");
		assertThatIllegalArgumentException()
			.isThrownBy(() -> new ApiSecurityProperties(true, ISSUER, null, List.of("a"), "G"))
			.withMessageContaining("COGNITO_TOKEN_USE");
		assertThatIllegalArgumentException()
			.isThrownBy(() -> new ApiSecurityProperties(true, ISSUER, TokenUse.ID, null, "G"))
			.withMessageContaining("COGNITO_CLIENT_IDS");
		assertThatIllegalArgumentException()
			.isThrownBy(() -> new ApiSecurityProperties(true, ISSUER, TokenUse.ID, List.of("a"), " "))
			.withMessageContaining("SECURITY_REQUIRED_GROUP");
	}

	@Test
	void should_not_require_anything_when_disabled() {
		assertThat(new ApiSecurityProperties(false, null, TokenUse.ID, null, "FLEET_ADMIN").enabled()).isFalse();
	}

	@Test
	void should_map_token_use_to_its_client_claim() {
		assertThat(TokenUse.ID.claimValue()).isEqualTo("id");
		assertThat(TokenUse.ID.clientClaim()).isEqualTo("aud");
		assertThat(TokenUse.ACCESS.claimValue()).isEqualTo("access");
		assertThat(TokenUse.ACCESS.clientClaim()).isEqualTo("client_id");
	}

}
