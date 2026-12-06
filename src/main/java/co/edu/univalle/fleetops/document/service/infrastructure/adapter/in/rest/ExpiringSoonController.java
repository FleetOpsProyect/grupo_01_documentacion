package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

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

import co.edu.univalle.fleetops.document.service.application.port.in.ExpiringSoonQuery;
import co.edu.univalle.fleetops.document.service.application.port.in.ExpiringSoonUseCase;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;

/**
 * Endpoint de documentos próximos a vencer (HU-DOC-08).
 *
 * <p>Los parámetros se reciben como texto para responder 400 con los mensajes de la historia de usuario, y no con el
 * mensaje genérico de Spring.
 */
@RestController
@RequestMapping("/documents")
public class ExpiringSoonController {

	private final ExpiringSoonUseCase expiringSoon;

	public ExpiringSoonController(ExpiringSoonUseCase expiringSoon) {
		this.expiringSoon = expiringSoon;
	}

	/**
	 * Devuelve los documentos que vencen entre hoy y hoy + days.
	 */
	@Operation(operationId = "listExpiringSoonDocuments", tags = OpenApiTags.MANAGEMENT,
			summary = "Consultar los documentos próximos a vencer",
			description = """
					Lista los documentos activos que vencen entre hoy y hoy + `days` (HU-DOC-08), del que vence \
					primero al que vence después. Cada uno trae la placa del vehículo o el nombre del conductor, \
					tomados de la réplica local. Es de solo lectura.

					Un documento que vence hoy aparece con `days_remaining` 0. PROPERTY_CARD nunca aparece: no vence. \
					Si no se envía `days`, se usan 30.""")
	@ApiResponse(responseCode = "200", description = "Página de documentos por vencer; `content` vacío si no hay.",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ExpiringSoonResponse.class),
					examples = @ExampleObject(name = "por_vencer", value = OpenApiExamples.EXPIRING_SOON)))
	@ApiResponse(responseCode = "400",
			description = "`days` no es un entero de 1 a 365, `document_type` es PROPERTY_CARD o no existe, o un "
					+ "parámetro de filtro o de paginación es inválido.",
			content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
					schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "days_invalido", value = OpenApiExamples.ERROR_INVALID_DAYS)))
	@GetMapping("/expiring-soon")
	public ExpiringSoonResponse expiringSoon(
			@Parameter(description = "Horizonte en días, de 1 a 365. Por defecto 30.",
					schema = @Schema(type = "integer", minimum = "1", maximum = "365", defaultValue = "30"))
			@RequestParam(name = "days", required = false) String days,
			@Parameter(description = "Tipo de documento. PROPERTY_CARD no se admite porque no vence.",
					schema = @Schema(implementation = DocumentTypeCode.class,
							allowableValues = { "SOAT", "TECHNICAL_INSPECTION", "DRIVER_LICENSE" }))
			@RequestParam(name = "document_type", required = false) String documentType,
			@Parameter(description = "Tipo de propietario.", schema = @Schema(implementation = OwnerType.class))
			@RequestParam(name = "owner_type", required = false) String ownerType,
			@Parameter(description = "Número de página, desde 0.",
					schema = @Schema(type = "integer", minimum = "0", defaultValue = "0"))
			@RequestParam(name = "page", required = false) String page,
			@Parameter(description = "Elementos por página, de 1 a 100.",
					schema = @Schema(type = "integer", minimum = "1", maximum = "100", defaultValue = "20"))
			@RequestParam(name = "size", required = false) String size) {
		ExpiringSoonQuery query = new ExpiringSoonQuery(
				QueryParameters.toInt(days, ExpiringSoonQuery.DEFAULT_DAYS, ExpiringSoonQuery.INVALID_DAYS),
				QueryParameters.toEnum(documentType, DocumentTypeCode.class, "document_type"),
				QueryParameters.toEnum(ownerType, OwnerType.class, "owner_type"),
				QueryParameters.toPageQuery(page, size));
		return ExpiringSoonResponse.of(this.expiringSoon.findExpiringSoon(query));
	}

}
