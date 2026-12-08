package co.edu.univalle.fleetops.document.service.infrastructure.config;

import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import io.swagger.v3.core.jackson.ModelResolver;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.providers.ObjectMapperProvider;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.OpenApiTags;

/**
 * Documentación viva de la API (OpenAPI 3.1 + Swagger UI): el contrato se genera desde los controllers y los DTO, así
 * que no se desincroniza en silencio del código. Se sirve en {@code /swagger-ui.html} y {@code /v3/api-docs}, y se
 * apaga con {@code OPENAPI_ENABLED=false}.
 *
 * <p>Aquí está lo que no pertenece a un solo endpoint: los datos generales de la API, el nombre de los campos en
 * snake_case, la cabecera {@code X-Correlation-Id}, los errores 500 y 503 que puede dar cualquier operación y
 * {@code GET /health}, que no es un controller sino Actuator.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true", matchIfMissing = true)
public class OpenApiConfiguration {

	static final String CORRELATION_ID = "X-Correlation-Id";

	static final String CORRELATION_ID_COMPONENT = "CorrelationId";

	static final String PROBLEM_JSON = "application/problem+json";

	static final String ACTUATOR_JSON = "application/vnd.spring-boot.actuator.v3+json";

	static final String SECURITY_SCHEME = "cognito";

	/**
	 * Única operación de {@code /documents} sin token: le basta el secreto del API Gateway que valida Caddy.
	 */
	static final String PUBLIC_DOCUMENTS_PATH = "/documents/validity-check";

	private static final String DESCRIPTION = """
			API REST del servicio de **Documentación y Seguros** de FleetOps. Controla la vigencia del SOAT, la \
			revisión tecnomecánica y la licencia de conducción, verifica que cada vehículo tenga su tarjeta de \
			propiedad y avisa **antes** de que un documento venza.

			### Cómo probarla
			1. Con `docker compose up`, la base trae propietarios de prueba (`database/document_seed_dev.sql`): \
			vehículos activos `01960000-0000-7000-8000-000000000001` (ABC123) y `...0002` (DEF456), vehículo dado de \
			baja `...0003`; conductor activo `01960000-0000-7000-8000-000000000101` y conductor inactivo `...0102`.
			2. Cada operación trae ejemplos que usan esos ids: abra la operación, pulse **Try it out** y **Execute**.
			3. Para repetir un registro, cambie `document_number`: es único por tipo de documento.
			4. Un propietario tiene como máximo un documento activo por tipo. Para cambiarlo, use la renovación.

			### Convenciones
			- JSON en `snake_case`. Fechas `YYYY-MM-DD`. Marcas de tiempo ISO 8601 con el desfase de \
			Colombia (`-05:00`).
			- `VALID`, `EXPIRING_SOON` y `EXPIRED` se calculan por fecha (America/Bogota) en cada consulta. `REPLACED` \
			y `CANCELLED` son estados finales.
			- Errores en Problem Details (RFC 9457), con mensajes en español y `detalles` por campo en los 422: \
			**400** parámetro o JSON inválido, **404** no existe, **409** conflicto, **422** regla de negocio, \
			**503** base de datos no disponible.
			- Paginación: `page` desde 0 y `size` de 1 a 100 (20 por defecto).
			- `X-Correlation-Id`: opcional en la petición (UUID); toda respuesta lo incluye y sirve para rastrear la \
			operación en los logs.
			- Seguridad: los endpoints de `/documents` exigen un JWT de Amazon Cognito (ID token por defecto) en \
			`Authorization: Bearer <token>` con el grupo `FLEET_ADMIN` en `cognito:groups`: **401** sin token o con \
			un token inválido, **403** sin el grupo. `GET /documents/validity-check` y `GET /health` no piden token. \
			Pulse **Authorize** para probar. En desarrollo se desactiva con `SECURITY_ENABLED=false`.

			### Referencias
			DAS: `context/G01_DAS_Documentos.md` · Endpoints y eventos: `docs/G01_Endpoints_Documentacion.xlsx` · \
			Historias de usuario: `docs/G01_Historias_Usuario.md`
			""";

	/**
	 * swagger-core, que usa springdoc, sigue sobre Jackson 2, mientras la aplicación usa Jackson 3: no ve la estrategia
	 * {@code SNAKE_CASE} de {@code spring.jackson}. Sin este resolutor, Swagger mostraría los campos en camelCase
	 * ({@code documentType}) y «Try it out» enviaría nombres que el servicio no reconoce.
	 */
	@Bean
	ModelResolver snakeCaseModelResolver(ObjectMapperProvider objectMapperProvider) {
		ObjectMapper mapper = objectMapperProvider.jsonMapper().copy();
		mapper.setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
		return new ModelResolver(mapper);
	}

	@Bean
	OpenAPI documentsOpenApi(ObjectProvider<BuildProperties> buildProperties) {
		BuildProperties build = buildProperties.getIfAvailable();
		String version = (build != null) ? build.getVersion() : "desarrollo";
		return new OpenAPI()
			.info(new Info().title("FleetOps · Documentación y Seguros: API REST")
				.version(version)
				.description(DESCRIPTION))
			// URL relativa: «Try it out» llama al mismo servidor que sirve esta documentación, en cualquier ambiente
			.servers(List.of(new Server().url("/").description("Este servidor")))
			.tags(List.of(
					new Tag().name(OpenApiTags.DOCUMENTS)
						.description("Registro, consulta, corrección, anulación y renovación de documentos "
								+ "(HU-DOC-01 a 05)."),
					new Tag().name(OpenApiTags.MANAGEMENT)
						.description("Documentos por vencer, cumplimiento y vigencia de la documentación obligatoria "
								+ "(HU-DOC-08, 09 y 12). Son de solo lectura."),
					new Tag().name(OpenApiTags.OPERATION).description("Salud del servicio (HU-DOC-11).")));
	}

	/**
	 * Lo transversal a todas las operaciones.
	 */
	@Bean
	OpenApiCustomizer documentsOpenApiCustomizer() {
		return openApi -> {
			Components components = openApi.getComponents();
			if (components == null) {
				components = new Components();
				openApi.setComponents(components);
			}
			components.addParameters(CORRELATION_ID_COMPONENT, correlationIdParameter());
			components.addHeaders(CORRELATION_ID_COMPONENT, correlationIdHeader());
			components.addSecuritySchemes(SECURITY_SCHEME, securityScheme());
			openApi.path("/health", healthPath());
			openApi.getPaths().values().forEach(OpenApiConfiguration::completeOperations);
			openApi.getPaths().forEach(OpenApiConfiguration::secureOperations);
		};
	}

	/**
	 * Las operaciones de {@code /documents}, salvo {@code GET /documents/validity-check}, exigen el JWT de Cognito con
	 * el grupo requerido ({@code SecurityConfiguration}).
	 */
	private static void secureOperations(String path, PathItem item) {
		if (!path.startsWith("/documents")) {
			return;
		}
		item.readOperationsMap().forEach((method, operation) -> {
			if (PUBLIC_DOCUMENTS_PATH.equals(path) && method == PathItem.HttpMethod.GET) {
				return;
			}
			operation.addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME));
			ApiResponses responses = operation.getResponses();
			responses.addApiResponse("401", problemResponse("Falta el token de Cognito o no es válido (firma, "
					+ "vencimiento, emisor, tipo o app client). El motivo exacto queda en el log del servicio.",
					"No autenticado", 401,
					"La petición requiere un token válido de Cognito en la cabecera Authorization."));
			responses.addApiResponse("403", problemResponse("El token es válido, pero el usuario no pertenece al "
					+ "grupo requerido (FLEET_ADMIN).", "Acceso denegado", 403,
					"El usuario no pertenece al grupo autorizado para esta operación."));
			responses.values()
				.forEach(response -> response.addHeaderObject(CORRELATION_ID,
						new Header().$ref("#/components/headers/" + CORRELATION_ID_COMPONENT)));
		});
	}

	private static SecurityScheme securityScheme() {
		return new SecurityScheme().type(SecurityScheme.Type.HTTP)
			.scheme("bearer")
			.bearerFormat("JWT")
			.description("ID token de Amazon Cognito (pool del API Gateway) con el grupo FLEET_ADMIN en "
					+ "cognito:groups. Pegue solo el token, sin «Bearer».");
	}

	private static void completeOperations(PathItem path) {
		path.readOperations().forEach(operation -> {
			operation.addParametersItem(new Parameter().$ref("#/components/parameters/" + CORRELATION_ID_COMPONENT));
			ApiResponses responses = operation.getResponses();
			if (!responses.containsKey("500")) {
				responses.addApiResponse("500", problemResponse("Error inesperado. Use el X-Correlation-Id para "
						+ "rastrearlo en los logs.", "Error interno", 500,
						"Ocurrió un error inesperado. Use el X-Correlation-Id para rastrearlo."));
			}
			if (!responses.containsKey("503")) {
				responses.addApiResponse("503", problemResponse("La base de datos no está disponible. Responde en "
						+ "menos de 2 segundos.", "Servicio no disponible", 503,
						"El servicio no puede atender la solicitud en este momento. Intente de nuevo más tarde."));
			}
			responses.values()
				.forEach(response -> response.addHeaderObject(CORRELATION_ID,
						new Header().$ref("#/components/headers/" + CORRELATION_ID_COMPONENT)));
		});
	}

	private static Parameter correlationIdParameter() {
		return new Parameter().in("header")
			.name(CORRELATION_ID)
			.required(false)
			.description("Identificador de correlación (UUID) para rastrear la operación en los logs. Si no se envía "
					+ "o no es un UUID válido, el servicio genera uno. Toda respuesta lo devuelve.")
			// Sin ejemplo a propósito: Swagger UI lo precargaría y todas las pruebas llevarían el mismo id
			.schema(new StringSchema().format("uuid"));
	}

	private static Header correlationIdHeader() {
		return new Header().description("Identificador de correlación de la operación (UUID).")
			.schema(new StringSchema().format("uuid").example("6f1c2b7e-3d4a-4b5c-9d6e-7f8a9b0c1d2e"));
	}

	private static ApiResponse problemResponse(String description, String title, int status, String detail) {
		String example = """
				{"title": "%s", "status": %d, "detail": "%s", "instance": "/documents"}""".formatted(title, status,
				detail);
		MediaType media = new MediaType().schema(new Schema<>().$ref("#/components/schemas/ProblemDetails"));
		media.addExamples("default", new io.swagger.v3.oas.models.examples.Example().value(parse(example)));
		return new ApiResponse().description(description).content(new Content().addMediaType(PROBLEM_JSON, media));
	}

	/**
	 * {@code GET /health} lo sirve Actuator, no un controller, así que se documenta aquí. Responde por el puerto de la
	 * API (no por el de las métricas) y lo usan docker compose y el despliegue.
	 */
	private static PathItem healthPath() {
		Schema<?> status = new ObjectSchema()
			.addProperty("status", new StringSchema()._enum(List.of("UP", "DOWN")).description("Estado del servicio."))
			.description("Estado del servicio según su base de datos.");
		Operation get = new Operation().addTagsItem(OpenApiTags.OPERATION)
			.operationId("getHealth")
			.summary("Estado del servicio")
			.description("Indica si el servicio puede atender peticiones: `UP` cuando la base de datos responde y "
					+ "`DOWN` cuando no. Con la base caída responde 503 en menos de 2 segundos, en lugar de quedarse "
					+ "colgado (HU-DOC-11). No incluye detalles internos.")
			.responses(new ApiResponses().addApiResponse("200", healthResponse("El servicio está disponible.", status,
					"UP"))
				.addApiResponse("503", healthResponse("La base de datos no está disponible.", status, "DOWN")));
		get.addParametersItem(new Parameter().$ref("#/components/parameters/" + CORRELATION_ID_COMPONENT));
		get.getResponses()
			.values()
			.forEach(response -> response.addHeaderObject(CORRELATION_ID,
					new Header().$ref("#/components/headers/" + CORRELATION_ID_COMPONENT)));
		return new PathItem().get(get);
	}

	private static ApiResponse healthResponse(String description, Schema<?> schema, String status) {
		MediaType media = new MediaType().schema(schema);
		media.addExamples("default",
				new io.swagger.v3.oas.models.examples.Example().value(parse("{\"status\": \"" + status + "\"}")));
		return new ApiResponse().description(description).content(new Content().addMediaType(ACTUATOR_JSON, media));
	}

	/**
	 * Convierte el texto en un objeto JSON: sin esto, Swagger mostraría el ejemplo como un texto entre comillas.
	 */
	private static Object parse(String json) {
		try {
			return Json.mapper().readTree(json);
		}
		catch (JsonProcessingException ex) {
			throw new IllegalStateException("Ejemplo de OpenAPI con JSON inválido: " + json, ex);
		}
	}

}
