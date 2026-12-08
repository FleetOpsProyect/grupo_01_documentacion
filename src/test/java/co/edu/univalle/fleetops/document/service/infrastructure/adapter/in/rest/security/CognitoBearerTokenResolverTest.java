package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CognitoBearerTokenResolverTest {

	private static final String JWT = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ4In0.c2lnbmF0dXJh";

	private final CognitoBearerTokenResolver resolver = new CognitoBearerTokenResolver();

	@ParameterizedTest
	@ValueSource(strings = { "Bearer " + JWT, "bearer " + JWT, "BEARER  " + JWT, JWT, "  Bearer " + JWT + "  " })
	void should_extract_the_token(String header) {
		assertThat(this.resolver.resolve(request(header))).isEqualTo(JWT);
	}

	@Test
	void should_return_null_without_header() {
		assertThat(this.resolver.resolve(new MockHttpServletRequest())).isNull();
		assertThat(this.resolver.resolve(request("   "))).isNull();
	}

	@ParameterizedTest
	@ValueSource(strings = { "Basic dXNlcjpwYXNz", "Bearer", "Bearer a b", "Bearer abc", "no-es-un-token" })
	void should_reject_a_malformed_header(String header) {
		assertThatThrownBy(() -> this.resolver.resolve(request(header)))
			.isInstanceOf(InvalidBearerTokenException.class)
			.hasMessage(CognitoBearerTokenResolver.MALFORMED_HEADER);
	}

	private static MockHttpServletRequest request(String header) {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.addHeader(HttpHeaders.AUTHORIZATION, header);
		return request;
	}

}
