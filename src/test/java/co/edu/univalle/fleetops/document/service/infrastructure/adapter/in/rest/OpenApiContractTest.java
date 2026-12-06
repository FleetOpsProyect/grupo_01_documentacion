package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import co.edu.univalle.fleetops.document.service.application.port.in.PageResult;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentStatus;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrato de la documentación viva (Swagger UI / OpenAPI). Es la prueba que hace que la documentación no se
 * desincronice en silencio del código: falla si alguien agrega un endpoint sin documentarlo, si un campo aparece en
 * camelCase, si un ejemplo ya no cumple su esquema, o si el contrato exportado en {@code docs/openapi.yaml} quedó
 * desactualizado.
 *
 * <p>Para actualizar el contrato exportado después de cambiar la API:
 * {@code OPENAPI_UPDATE=true ./gradlew test --tests '*OpenApiContractTest'}. No necesita Docker ni base de datos.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiContractTest {

	/**
	 * Todas las operaciones del servicio, como las define el DAS (sec. 7). {@code GET /health} no es un controller:
	 * lo sirve Actuator y lo agrega {@code OpenApiConfiguration}.
	 */
	private static final Set<String> EXPECTED_OPERATIONS = Set.of("GET /documents", "POST /documents",
			"GET /documents/{id}", "PATCH /documents/{id}", "POST /documents/{id}/cancellation",
			"POST /documents/{id}/renewals", "GET /documents/expiring-soon", "GET /documents/compliance",
			"GET /documents/validity-check", "GET /health");

	private static final String APPLICATION_PACKAGE = "co.edu.univalle.fleetops";

	private static final Pattern SNAKE_CASE = Pattern.compile("[a-z][a-z0-9]*(_[a-z0-9]+)*");

	private static final Path EXPORTED_CONTRACT = Path.of("docs", "openapi.yaml");

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	@Qualifier("requestMappingHandlerMapping")
	private RequestMappingHandlerMapping handlerMapping;

	@Test
	void should_document_exactly_the_operations_of_the_service() throws Exception {
		// Act
		Set<String> documented = operations(spec());

		// Assert
		assertThat(documented).containsExactlyInAnyOrderElementsOf(EXPECTED_OPERATIONS);
	}

	@Test
	void should_document_every_endpoint_the_application_exposes() throws Exception {
		// Arrange: lo que Spring MVC mapea de verdad, sin pasar por la documentación
		Set<String> mapped = new TreeSet<>();
		for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : this.handlerMapping.getHandlerMethods().entrySet()) {
			RequestMappingInfo info = entry.getKey();
			if (!entry.getValue().getBeanType().getPackageName().startsWith(APPLICATION_PACKAGE)) {
				continue;
			}
			for (String pattern : info.getPathPatternsCondition().getPatternValues()) {
				for (RequestMethod method : info.getMethodsCondition().getMethods()) {
					mapped.add(method.name() + " " + pattern);
				}
			}
		}

		// Act
		Set<String> documented = operations(spec());

		// Assert: un endpoint nuevo sin anotaciones de OpenAPI aparece aquí como faltante
		assertThat(mapped).isNotEmpty();
		assertThat(documented).containsAll(mapped);
	}

	@Test
	void should_give_every_operation_an_id_summary_tag_and_a_success_response() throws Exception {
		// Arrange
		JsonNode spec = spec();
		Set<String> ids = new TreeSet<>();
		List<String> problems = new ArrayList<>();

		// Act
		forEachOperation(spec, (key, operation) -> {
			String id = text(operation, "operationId");
			if (id.isBlank() || !ids.add(id)) {
				problems.add(key + ": operationId vacío o repetido (" + id + ")");
			}
			if (text(operation, "summary").isBlank()) {
				problems.add(key + ": sin summary");
			}
			if (text(operation, "description").isBlank()) {
				problems.add(key + ": sin description");
			}
			if (operation.path("tags").isEmpty()) {
				problems.add(key + ": sin tag");
			}
			boolean hasSuccess = false;
			for (String code : operation.path("responses").propertyNames()) {
				hasSuccess |= code.startsWith("2");
			}
			if (!hasSuccess) {
				problems.add(key + ": sin respuesta 2xx");
			}
		});

		// Assert
		assertThat(problems).isEmpty();
	}

	@Test
	void should_document_the_error_responses_of_every_operation() throws Exception {
		// Arrange
		List<String> problems = new ArrayList<>();

		// Act
		forEachOperation(spec(), (key, operation) -> {
			for (String code : List.of("500", "503")) {
				if (operation.path("responses").path(code).isMissingNode()) {
					problems.add(key + ": sin respuesta " + code);
				}
			}
			operation.path("responses").properties().forEach(entry -> {
				if (entry.getKey().startsWith("4") && entry.getValue().path("content").isMissingNode()) {
					problems.add(key + ": la respuesta " + entry.getKey() + " no documenta su cuerpo");
				}
			});
		});

		// Assert
		assertThat(problems).isEmpty();
	}

	@Test
	void should_name_every_field_and_query_parameter_in_snake_case() throws Exception {
		// Arrange
		JsonNode spec = spec();
		List<String> notSnakeCase = new ArrayList<>();

		// Act
		spec.path("components").path("schemas").properties().forEach(schema -> {
			for (String property : schema.getValue().path("properties").propertyNames()) {
				if (!SNAKE_CASE.matcher(property).matches()) {
					notSnakeCase.add(schema.getKey() + "." + property);
				}
			}
		});
		forEachOperation(spec, (key, operation) -> {
			for (JsonNode parameter : operation.path("parameters")) {
				String in = text(parameter, "in");
				if ("query".equals(in) && !SNAKE_CASE.matcher(text(parameter, "name")).matches()) {
					notSnakeCase.add(key + " ?" + text(parameter, "name"));
				}
			}
		});

		// Assert (camelCase aquí significa que Swagger enviaría nombres que el servicio no reconoce)
		assertThat(notSnakeCase).isEmpty();
	}

	@Test
	void should_list_the_enum_values_of_the_java_enums() throws Exception {
		// Arrange
		JsonNode schemas = spec().path("components").path("schemas");

		// Act + Assert: una sola fuente de verdad, el enum de Java
		assertThat(enumValues(schemas.path("RegisterDocumentRequest").path("properties").path("document_type")))
			.containsExactlyElementsOf(names(DocumentTypeCode.values()));
		assertThat(enumValues(schemas.path("RegisterDocumentRequest").path("properties").path("owner_type")))
			.containsExactlyElementsOf(names(OwnerType.values()));
		assertThat(enumValues(schemas.path("DocumentResponse").path("properties").path("status")))
			.containsExactlyElementsOf(names(DocumentStatus.values()));
		assertThat(enumValues(schemas.path("DocumentResponse").path("properties").path("document_type")))
			.containsExactlyElementsOf(names(DocumentTypeCode.values()));
	}

	@Test
	void should_publish_every_example_as_a_json_object_that_matches_its_schema() throws Exception {
		// Arrange
		JsonNode spec = spec();
		JsonNode schemas = spec.path("components").path("schemas");
		List<String> problems = new ArrayList<>();
		int[] checked = { 0 };

		// Act
		forEachOperation(spec, (key, operation) -> {
			collectExamples(operation.path("requestBody").path("content"), key + " (petición)", schemas, true,
					problems, checked);
			operation.path("responses").properties().forEach(response -> collectExamples(
					response.getValue().path("content"), key + " (" + response.getKey() + ")", schemas, false,
					problems, checked));
		});

		// Assert
		assertThat(checked[0]).as("ejemplos revisados").isGreaterThan(40);
		assertThat(problems).isEmpty();
	}

	@Test
	void should_not_leave_dangling_references() throws Exception {
		// Arrange
		JsonNode spec = spec();
		List<String> dangling = new ArrayList<>();

		// Act
		findReferences(spec, spec, dangling);

		// Assert
		assertThat(dangling).isEmpty();
	}

	@Test
	void should_describe_every_schema_as_the_application_really_serializes_it() throws Exception {
		// Arrange
		JsonNode schemas = spec().path("components").path("schemas");
		Instant now = Instant.parse("2026-12-06T15:00:00Z");
		LocalDate today = LocalDate.of(2026, 12, 6);
		UUID id = UUID.fromString("01960000-0000-7000-8000-000000000001");

		DocumentResponse document = new DocumentResponse(id, DocumentTypeCode.SOAT, OwnerType.VEHICLE, id, "AT-1",
				"Seguros", today, today, null, DocumentStatus.VALID, 1, null, null, null, now, now);

		// Act + Assert: los nombres del esquema son los que el JSON lleva de verdad
		assertSchemaMatches(schemas, "DocumentResponse", document);
		assertSchemaMatches(schemas, "DocumentPage", new PageResult<>(List.of(document), 0, 20, 1, 1));
		assertSchemaMatches(schemas, "ComplianceResponse",
				new ComplianceResponse(OwnerType.VEHICLE, id, today, true, List.of(), List.of()));
		assertSchemaMatches(schemas, "ComplianceDocumentResponse", new ComplianceResponse.ComplianceDocumentResponse(
				id, DocumentTypeCode.SOAT, DocumentStatus.VALID, today, 1));
		assertSchemaMatches(schemas, "ExpiringSoonResponse",
				new ExpiringSoonResponse(30, today, List.of(), 0, 20, 0, 0));
		assertSchemaMatches(schemas, "ExpiringDocumentResponse", new ExpiringSoonResponse.ExpiringDocumentResponse(
				id, DocumentTypeCode.SOAT, OwnerType.VEHICLE, id, "AT-1", "ABC123", null, today, 1,
				DocumentStatus.EXPIRING_SOON));
		assertSchemaMatches(schemas, "ValidityCheckResponse", new ValidityCheckResponse(0, 20, 0, 0, List.of()));
		assertSchemaMatches(schemas, "EligibleOwnerResponse",
				new ValidityCheckResponse.EligibleOwnerResponse(id, "ABC123", null, List.of()));
		assertSchemaMatches(schemas, "ValidDocumentResponse",
				new ValidityCheckResponse.ValidDocumentResponse(DocumentTypeCode.SOAT, today));
		assertSchemaMatches(schemas, "RegisterDocumentRequest", new RegisterDocumentRequest("SOAT", "VEHICLE", id,
				"AT-1", "Seguros", today, today, null));
		assertSchemaMatches(schemas, "RenewDocumentRequest",
				new RenewDocumentRequest("AT-1", "Seguros", today, today, null));
		assertSchemaMatches(schemas, "CancelDocumentRequest", new CancelDocumentRequest("motivo"));
		assertSchemaMatches(schemas, "ProblemDetails", new ProblemDetailsResponse("about:blank", "t", 422, "d", "/",
				List.of(new ProblemDetailsResponse.FieldError("c", "m"))));
		assertSchemaMatches(schemas, "FieldError", new ProblemDetailsResponse.FieldError("c", "m"));
	}

	@Test
	void should_document_the_fields_the_correction_endpoint_accepts() throws Exception {
		// Arrange
		JsonNode correction = spec().path("components").path("schemas").path("CorrectDocumentRequest");

		// Act
		List<String> documented = new ArrayList<>();
		correction.path("properties").propertyNames().forEach(documented::add);

		// Assert: son los campos que DocumentCorrectionRequestMapper deja modificar; todos opcionales
		assertThat(documented).containsExactlyInAnyOrder("document_number", "issuing_entity", "issue_date",
				"expiration_date", "license_category");
		assertThat(correction.path("required").isMissingNode()).isTrue();
	}

	@Test
	void should_serve_swagger_ui() throws Exception {
		// Act + Assert
		this.mockMvc.perform(get("/swagger-ui.html"))
			.andExpect(status().is3xxRedirection())
			.andExpect(header().string("Location", "/swagger-ui/index.html"));
		this.mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
	}

	@Test
	void should_keep_the_exported_contract_up_to_date() throws Exception {
		// Arrange
		String generated = normalize(this.mockMvc.perform(get("/v3/api-docs.yaml"))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8));
		if ("true".equalsIgnoreCase(System.getenv("OPENAPI_UPDATE"))) {
			Files.createDirectories(EXPORTED_CONTRACT.getParent());
			Files.writeString(EXPORTED_CONTRACT, generated, StandardCharsets.UTF_8);
		}

		// Act
		String committed = Files.exists(EXPORTED_CONTRACT)
				? normalize(Files.readString(EXPORTED_CONTRACT, StandardCharsets.UTF_8)) : "";

		// Assert
		assertThat(committed)
			.as("docs/openapi.yaml debe coincidir con el contrato que genera el código. Para actualizarlo: "
					+ "OPENAPI_UPDATE=true ./gradlew test --tests '*OpenApiContractTest' (en Windows PowerShell: "
					+ "$env:OPENAPI_UPDATE='true'; ./gradlew test --tests '*OpenApiContractTest')")
			.isEqualTo(generated);
	}

	// -- Utilidades -------------------------------------------------------------------------------------------

	private JsonNode spec() throws Exception {
		String body = this.mockMvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);
		return this.jsonMapper.readTree(body);
	}

	private static Set<String> operations(JsonNode spec) {
		Set<String> operations = new TreeSet<>();
		forEachOperation(spec, (key, operation) -> operations.add(key));
		return operations;
	}

	private static void forEachOperation(JsonNode spec, BiConsumer<String, JsonNode> action) {
		Set<String> methods = Set.of("get", "post", "put", "patch", "delete");
		spec.path("paths").properties().forEach(path -> path.getValue().properties().forEach(operation -> {
			if (methods.contains(operation.getKey())) {
				action.accept(operation.getKey().toUpperCase(Locale.ROOT) + " " + path.getKey(),
						operation.getValue());
			}
		}));
	}

	private static String text(JsonNode node, String field) {
		return node.path(field).asString("");
	}

	private static List<String> enumValues(JsonNode schema) {
		List<String> values = new ArrayList<>();
		schema.path("enum").forEach(value -> values.add(value.asString()));
		return values;
	}

	private static List<String> names(Enum<?>[] values) {
		return Arrays.stream(values).map(Enum::name).toList();
	}

	private static void collectExamples(JsonNode content, String where, JsonNode schemas, boolean request,
			List<String> problems, int[] checked) {
		content.properties().forEach(media -> {
			JsonNode schemaRef = media.getValue().path("schema").path("$ref");
			JsonNode schema = schemaRef.isString()
					? schemas.path(schemaRef.asString().substring(schemaRef.asString().lastIndexOf('/') + 1))
					: null;
			media.getValue().path("examples").properties().forEach(example -> {
				checked[0]++;
				JsonNode value = example.getValue().path("value");
				String label = where + " ejemplo «" + example.getKey() + "»";
				if (!value.isObject()) {
					problems.add(label + " no es un objeto JSON (¿JSON inválido en la constante?)");
					return;
				}
				if (schema == null || schema.path("properties").isMissingNode()) {
					return;
				}
				Set<String> declared = new TreeSet<>();
				schema.path("properties").propertyNames().forEach(declared::add);
				Set<String> used = new TreeSet<>();
				value.propertyNames().forEach(used::add);
				if (!declared.containsAll(used)) {
					Set<String> unknown = new TreeSet<>(used);
					unknown.removeAll(declared);
					problems.add(label + " usa campos que el esquema no declara: " + unknown);
				}
				Set<String> required = new TreeSet<>();
				schema.path("required").forEach(name -> required.add(name.asString()));
				if (!used.containsAll(required)) {
					Set<String> missing = new TreeSet<>(required);
					missing.removeAll(used);
					problems.add(label + " omite campos obligatorios: " + missing);
				}
				if (!request && "ProblemDetails".equals(schemaRef.asString().replaceAll(".*/", ""))
						&& !used.contains("status")) {
					problems.add(label + " no trae «status»");
				}
			});
		});
	}

	private static void findReferences(JsonNode root, JsonNode node, List<String> dangling) {
		if (node.isObject()) {
			JsonNode ref = node.get("$ref");
			if (ref != null && ref.isString() && ref.asString().startsWith("#/")) {
				JsonNode target = root;
				for (String part : ref.asString().substring(2).split("/")) {
					target = target.path(part);
				}
				if (target.isMissingNode()) {
					dangling.add(ref.asString());
				}
			}
			node.values().forEach(child -> findReferences(root, child, dangling));
		}
		else if (node.isArray()) {
			node.forEach(child -> findReferences(root, child, dangling));
		}
	}

	private void assertSchemaMatches(JsonNode schemas, String schemaName, Object instance) {
		JsonNode serialized = this.jsonMapper.readTree(this.jsonMapper.writeValueAsString(instance));
		Set<String> actual = new TreeSet<>();
		serialized.propertyNames().forEach(actual::add);
		Set<String> documented = new TreeSet<>();
		schemas.path(schemaName).path("properties").propertyNames().forEach(documented::add);
		assertThat(documented).as("campos del esquema «%s» frente al JSON que el servicio escribe", schemaName)
			.containsExactlyElementsOf(actual);
	}

	private static String normalize(String text) {
		return text.replace("\r\n", "\n").stripTrailing() + "\n";
	}

}
