package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import co.edu.univalle.fleetops.document.service.application.port.in.InvalidQueryParameterException;
import co.edu.univalle.fleetops.document.service.application.port.in.ValidityCheckUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.ValidityCheckUseCase.ValidityCheckPage;
import co.edu.univalle.fleetops.document.service.application.port.in.ValidityCheckUseCase.ValidityCheckQuery;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;
import co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.ValidityCheckResponse.EligibleOwnerResponse;
import co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.ValidityCheckResponse.ValidDocumentResponse;

/**
 * GET /documents/validity-check (HU-DOC-12, DAS sec. 7): vehículos o conductores con toda su documentación
 * obligatoria vigente hasta una fecha.
 *
 * <p>Los parámetros se reciben como texto para responder 400 con un mensaje que nombra el parámetro del contrato
 * (criterio 4). owner_ids es una lista separada por comas (Excel de endpoints, «Listas en query»). Solo lectura: no
 * modifica datos ni publica eventos (criterio 5).
 */
@RestController
@RequestMapping("/documents")
public class ValidityCheckController {

	static final String DEFAULT_PAGE = "0";

	static final String DEFAULT_SIZE = "20";

	private final ValidityCheckUseCase validityCheck;

	public ValidityCheckController(ValidityCheckUseCase validityCheck) {
		this.validityCheck = validityCheck;
	}

	@Operation(operationId = "checkValidity", tags = OpenApiTags.MANAGEMENT,
			summary = "Consultar qué vehículos o conductores tienen su documentación vigente hasta una fecha",
			description = """
					Devuelve los vehículos o conductores cuyos documentos obligatorios están **vigentes hasta la \
					fecha dada** (HU-DOC-12). Es de solo lectura.

					Un propietario es apto si cada tipo obligatorio tiene un documento activo con `expiration_date` \
					igual o posterior a `valid_until`. PROPERTY_CARD no vence: basta con que esté `VALID`. Si le \
					falta un documento obligatorio, no es apto. Los propietarios no aptos no aparecen en `data`, y no \
					se explica el motivo. Un propietario dado de baja nunca es apto.

					Con `owner_ids` se evalúan solo esos propietarios (hasta 100); sin él, todos los activos de la \
					réplica local.""")
	@ApiResponse(responseCode = "200", description = "Página de propietarios aptos; `data` vacío si ninguno cumple.",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ValidityCheckResponse.class),
					examples = {
						@ExampleObject(name = "aptos", value = OpenApiExamples.VALIDITY_CHECK),
						@ExampleObject(name = "ninguno_apto", value = OpenApiExamples.VALIDITY_CHECK_EMPTY) }))
	@ApiResponse(responseCode = "400",
			description = "Falta `owner_type` o `valid_until`, `owner_type` o `valid_until` inválidos, `owner_ids` con "
					+ "algo que no es un UUID o con más de 100, o `page` o `size` inválidos.",
			content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
					schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "falta_fecha",
						value = OpenApiExamples.ERROR_VALIDITY_MISSING_DATE)))
	@ApiResponse(responseCode = "422", description = "`valid_until` es anterior a la fecha actual.",
			content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
					schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "fecha_pasada", value = OpenApiExamples.ERROR_VALIDITY_PAST_DATE)))
	@GetMapping("/validity-check")
	public ValidityCheckResponse validityCheck(
			@Parameter(description = "Tipo de propietario a evaluar.", required = true,
					schema = @Schema(implementation = OwnerType.class), example = "VEHICLE")
			@RequestParam(name = "owner_type", required = false) String ownerType,
			@Parameter(description = "Fecha hasta la que deben estar vigentes los documentos (YYYY-MM-DD). No puede "
					+ "ser anterior a la fecha actual.", required = true,
					schema = @Schema(type = "string", format = "date"), example = "2026-12-31")
			@RequestParam(name = "valid_until", required = false) String validUntil,
			@Parameter(description = "Hasta 100 UUID separados por coma, para evaluar solo esos propietarios. Si se "
					+ "omite, se evalúan todos los activos.",
					schema = @Schema(type = "string"),
					example = "01960000-0000-7000-8000-000000000001,01960000-0000-7000-8000-000000000002")
			@RequestParam(name = "owner_ids", required = false) String ownerIds,
			@Parameter(description = "Número de página, desde 0.",
					schema = @Schema(type = "integer", minimum = "0", defaultValue = "0"))
			@RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
			@Parameter(description = "Elementos por página, de 1 a 100.",
					schema = @Schema(type = "integer", minimum = "1", maximum = "100", defaultValue = "20"))
			@RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
		ValidityCheckQuery query = new ValidityCheckQuery(parseOwnerType(ownerType), parseDate(validUntil),
				parseOwnerIds(ownerIds), parseInt(page, ValidityCheckQuery.PAGE_MESSAGE),
				parseInt(size, ValidityCheckQuery.SIZE_MESSAGE));
		return toResponse(this.validityCheck.check(query));
	}

	private static OwnerType parseOwnerType(String value) {
		if (value == null) {
			return null;
		}
		try {
			return OwnerType.valueOf(value.strip());
		}
		catch (IllegalArgumentException ex) {
			throw new InvalidQueryParameterException(ValidityCheckQuery.OWNER_TYPE_MESSAGE);
		}
	}

	private static LocalDate parseDate(String value) {
		if (value == null) {
			return null;
		}
		try {
			return LocalDate.parse(value.strip());
		}
		catch (DateTimeParseException ex) {
			throw new InvalidQueryParameterException(ValidityCheckQuery.VALID_UNTIL_MESSAGE);
		}
	}

	/**
	 * Lista separada por comas; vacía u omitida evalúa a todos los propietarios activos. Los repetidos cuentan una
	 * vez.
	 */
	static Set<UUID> parseOwnerIds(String value) {
		if (value == null || value.isBlank()) {
			return Set.of();
		}
		String[] items = value.split(",", -1);
		if (items.length > ValidityCheckQuery.MAX_OWNER_IDS) {
			throw new InvalidQueryParameterException(ValidityCheckQuery.OWNER_IDS_LIMIT_MESSAGE);
		}
		Set<UUID> ids = new LinkedHashSet<>();
		for (String item : items) {
			try {
				ids.add(UUID.fromString(item.strip()));
			}
			catch (IllegalArgumentException ex) {
				throw new InvalidQueryParameterException(
						"El parámetro 'owner_ids' debe ser una lista de UUID separados por coma.");
			}
		}
		return ids;
	}

	private static int parseInt(String value, String message) {
		try {
			return Integer.parseInt(value.strip());
		}
		catch (NumberFormatException ex) {
			throw new InvalidQueryParameterException(message);
		}
	}

	private static ValidityCheckResponse toResponse(ValidityCheckPage page) {
		List<EligibleOwnerResponse> data = page.data()
			.stream()
			.map(owner -> new EligibleOwnerResponse(owner.ownerId(), owner.licensePlate(), owner.fullName(),
					owner.documents()
						.stream()
						.map(document -> new ValidDocumentResponse(document.documentType(), document.expirationDate()))
						.toList()))
			.toList();
		return new ValidityCheckResponse(page.page(), page.size(), page.totalElements(), page.totalPages(), data);
	}

}
