package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import co.edu.univalle.fleetops.document.service.infrastructure.config.ApiSecurityProperties;
import co.edu.univalle.fleetops.document.service.infrastructure.config.ApiSecurityProperties.TokenUse;

import static org.assertj.core.api.Assertions.assertThat;

class CognitoJwtValidatorTest {

	private static final String ISSUER = "https://cognito-idp.us-east-1.amazonaws.com/us-east-1_TEST";

	private static final Instant NOW = Instant.parse("2026-12-08T12:00:00Z");

	private final CognitoJwtValidator idValidator = validator(TokenUse.ID);

	@Test
	void should_accept_a_valid_id_token() {
		assertThat(this.idValidator.validate(idToken(b -> { })).hasErrors()).isFalse();
	}

	@Test
	void should_reject_an_expired_token() {
		// Arrange
		Jwt expired = idToken(b -> b.issuedAt(NOW.minusSeconds(3600)).expiresAt(NOW.minusSeconds(61)));

		// Act + Assert
		assertReason(this.idValidator.validate(expired), AuthFailureReason.EXPIRED);
	}

	@Test
	void should_tolerate_a_small_clock_skew() {
		assertThat(this.idValidator.validate(idToken(b -> b.expiresAt(NOW.minusSeconds(30)))).hasErrors()).isFalse();
	}

	@Test
	void should_reject_a_token_without_expiration() {
		assertReason(this.idValidator.validate(idToken(b -> b.claims(c -> c.remove("exp")))),
				AuthFailureReason.EXPIRED);
	}

	@Test
	void should_reject_a_token_that_is_not_valid_yet() {
		assertReason(this.idValidator.validate(idToken(b -> b.notBefore(NOW.plus(Duration.ofMinutes(5))))),
				AuthFailureReason.NOT_YET_VALID);
	}

	@Test
	void should_reject_another_issuer() {
		assertReason(this.idValidator.validate(idToken(b -> b.issuer(ISSUER + "x"))),
				AuthFailureReason.ISSUER_MISMATCH);
	}

	@Test
	void should_reject_an_access_token_when_id_tokens_are_expected() {
		assertReason(this.idValidator.validate(idToken(b -> b.claim("token_use", "access"))),
				AuthFailureReason.TOKEN_USE_MISMATCH);
	}

	@Test
	void should_reject_another_audience() {
		assertReason(this.idValidator.validate(idToken(b -> b.audience(List.of("otro")))),
				AuthFailureReason.CLIENT_MISMATCH);
	}

	@Test
	void should_check_client_id_on_access_tokens() {
		// Arrange
		CognitoJwtValidator accessValidator = validator(TokenUse.ACCESS);
		Consumer<Jwt.Builder> access = b -> b.claims(c -> c.remove("aud")).claim("token_use", "access");

		// Act + Assert
		assertThat(accessValidator.validate(idToken(access.andThen(b -> b.claim("client_id", "client-a"))))
			.hasErrors()).isFalse();
		assertReason(accessValidator.validate(idToken(access.andThen(b -> b.claim("client_id", "otro")))),
				AuthFailureReason.CLIENT_MISMATCH);
	}

	private static CognitoJwtValidator validator(TokenUse tokenUse) {
		return new CognitoJwtValidator(
				new ApiSecurityProperties(true, ISSUER, tokenUse, List.of("client-a", "client-b"), "FLEET_ADMIN"),
				Clock.fixed(NOW, ZoneOffset.UTC));
	}

	private static Jwt idToken(Consumer<Jwt.Builder> customizer) {
		Jwt.Builder builder = Jwt.withTokenValue("token")
			.header("alg", "RS256")
			.issuer(ISSUER)
			.subject("sub")
			.audience(List.of("client-b"))
			.claim("token_use", "id")
			.issuedAt(NOW.minusSeconds(60))
			.expiresAt(NOW.plus(Duration.ofHours(1)));
		customizer.accept(builder);
		return builder.build();
	}

	private static void assertReason(OAuth2TokenValidatorResult result, AuthFailureReason reason) {
		assertThat(result.getErrors()).extracting(OAuth2Error::getErrorCode).containsExactly(reason.name());
	}

}
