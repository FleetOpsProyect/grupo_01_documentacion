package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security;

import java.net.URI;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityFailureHandlerTest {

	@Test
	void should_register_every_reason_at_zero_on_startup() {
		// Arrange
		SimpleMeterRegistry registry = new SimpleMeterRegistry();

		// Act
		new SecurityFailureHandler("FLEET_ADMIN", URI.create("https://issuer/.well-known/jwks.json"), registry);

		// Assert: Prometheus necesita la muestra en 0 para contar el primer rechazo de cada motivo
		assertThat(registry.get(SecurityFailureHandler.METRIC).counters())
			.hasSize(AuthFailureReason.values().length)
			.extracting(Counter::count)
			.containsOnly(0.0);
	}

}
