package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class UnverifiedTokenClaimsTest {

	@Test
	void should_read_the_claims_useful_for_diagnosis() {
		// Arrange
		String token = jwt("{\"alg\":\"RS256\",\"kid\":\"k1\"}",
				"{\"sub\":\"s1\",\"iss\":\"https://issuer\",\"token_use\":\"id\",\"aud\":\"app\",\"exp\":1700000000,"
						+ "\"email\":\"persona@fleetops.test\"}");

		// Act
		UnverifiedTokenClaims claims = UnverifiedTokenClaims.of(token);

		// Assert
		assertThat(claims.asLogFields()).containsEntry("token.kid", "k1")
			.containsEntry("token.iss", "https://issuer")
			.containsEntry("token.token_use", "id")
			.containsEntry("token.client", "app")
			.containsEntry("token.exp", Instant.parse("2023-11-14T22:13:20Z"))
			.containsEntry("token.sub", "s1")
			.doesNotContainValue("persona@fleetops.test");
	}

	@Test
	void should_prefer_client_id_and_join_audiences() {
		assertThat(UnverifiedTokenClaims.of(jwt("{}", "{\"client_id\":\"c1\",\"aud\":[\"a\",\"b\"]}")).client())
			.isEqualTo("c1");
		assertThat(UnverifiedTokenClaims.of(jwt("{}", "{\"aud\":[\"a\",\"b\"]}")).client()).isEqualTo("a,b");
	}

	@Test
	void should_neutralize_line_breaks_and_long_values() {
		// Arrange
		String token = jwt("{\"kid\":\"k\\r\\nFALSO\"}", "{\"sub\":\"" + "x".repeat(500) + "\"}");

		// Act
		UnverifiedTokenClaims claims = UnverifiedTokenClaims.of(token);

		// Assert
		assertThat(claims.kid()).doesNotContain("\r", "\n");
		assertThat(claims.subject()).hasSizeLessThanOrEqualTo(203);
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { "abc", "abc.def.ghi", "e30.bm9wZQ.x", "!!.??.##" })
	void should_never_fail_on_garbage(String token) {
		assertThat(UnverifiedTokenClaims.of(token).asLogFields()).isNotNull();
	}

	private static String jwt(String header, String payload) {
		Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
		return encoder.encodeToString(header.getBytes(StandardCharsets.UTF_8)) + "."
				+ encoder.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + ".firma";
	}

}
