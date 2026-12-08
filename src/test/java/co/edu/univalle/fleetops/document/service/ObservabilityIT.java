package co.edu.univalle.fleetops.document.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifica que las métricas para Prometheus solo salgan por el puerto de gestión y que {@code GET /health} siga en
 * el puerto de la API (DAS sec. 7, HU-DOC-11).
 *
 * <p>Corre con la seguridad activa para comprobar que el JWT solo se exige en {@code /documents}: los chequeos de
 * salud y el scrape de Prometheus no llevan token.
 *
 * <p>Usa PostgreSQL 18 real con los scripts de {@code database/}. Si no hay Docker, la clase se omite.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = { "spring.jpa.hibernate.ddl-auto=validate",
				"spring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=true",
				// Seguridad activa: /health y /prometheus deben seguir abiertos (el JWKS no se consulta al arrancar)
				"fleetops.security.enabled=true",
				"fleetops.security.issuer-uri=http://localhost:9/us-east-1_TEST",
				"fleetops.security.client-ids=test-app-client" })
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class ObservabilityIT {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6-alpine3.24")
		.withCopyFileToContainer(MountableFile.forHostPath("database/document_schema.sql"),
				"/docker-entrypoint-initdb.d/01_document_schema.sql");

	private final HttpClient http = HttpClient.newHttpClient();

	@Value("${local.server.port}")
	private int apiPort;

	@Value("${local.management.port}")
	private int managementPort;

	@Test
	void should_expose_prometheus_metrics_on_the_management_port() throws Exception {
		// Act
		HttpResponse<String> response = get(this.managementPort, "/prometheus");

		// Assert
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains("jvm_memory_used_bytes", "hikaricp_connections",
				"fleetops_outbox_events", "application=\"fleetops-document-service\"");
	}

	@Test
	void should_keep_health_on_the_api_port() throws Exception {
		// Act
		HttpResponse<String> response = get(this.apiPort, "/health");

		// Assert
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains("\"status\":\"UP\"");
	}

	@Test
	void should_not_expose_prometheus_metrics_on_the_api_port() throws Exception {
		// Act
		HttpResponse<String> response = get(this.apiPort, "/prometheus");

		// Assert
		assertThat(response.statusCode()).isEqualTo(404);
		assertThat(response.body()).doesNotContain("jvm_memory_used_bytes");
	}

	@Test
	void should_ask_for_a_token_on_the_documents_api() throws Exception {
		// Act
		HttpResponse<String> response = get(this.apiPort, "/documents?page=0&size=1");

		// Assert
		assertThat(response.statusCode()).isEqualTo(401);
		assertThat(response.headers().firstValue("WWW-Authenticate")).hasValue("Bearer");
	}

	private HttpResponse<String> get(int port, String path) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build();
		return this.http.send(request, HttpResponse.BodyHandlers.ofString());
	}

}
