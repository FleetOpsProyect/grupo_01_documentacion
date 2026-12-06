package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;

/**
 * Respuesta de GET /documents/validity-check (HU-DOC-12, criterio 3): paginación y {@code data} con los propietarios
 * aptos (Excel de endpoints, O-16). Jackson la escribe en snake_case; {@code license_plate} y {@code full_name} salen
 * siempre, uno de ellos en null.
 */
@Schema(name = "ValidityCheckResponse", description = "Propietarios cuya documentación obligatoria está vigente hasta "
		+ "la fecha pedida, y los datos de paginación. Los que no cumplen no aparecen.")
public record ValidityCheckResponse(
		@Schema(description = "Número de página, desde 0.", example = "0") int page,
		@Schema(description = "Elementos por página (1 a 100).", example = "20") int size,
		@Schema(description = "Total de propietarios aptos, sumando todas las páginas.",
				example = "1") long totalElements,
		@Schema(description = "Total de páginas.", example = "1") int totalPages,
		@Schema(description = "Propietarios aptos de la página; vacío si ninguno cumple.")
		List<EligibleOwnerResponse> data) {

	/**
	 * @param licensePlate placa (vehículos); null en conductores
	 * @param fullName nombre (conductores); null en vehículos
	 */
	@Schema(name = "EligibleOwnerResponse", description = "Un propietario con toda su documentación obligatoria "
			+ "vigente.")
	public record EligibleOwnerResponse(
			@Schema(description = "Vehículo o conductor.",
					example = "01960000-0000-7000-8000-000000000001") UUID ownerId,
			@Schema(description = "Placa del vehículo. Vacía si es un conductor.", example = "ABC123",
					nullable = true) String licensePlate,
			@Schema(description = "Nombre del conductor. Vacío si es un vehículo.", nullable = true) String fullName,
			@Schema(description = "Documentos que respaldan que cumple.") List<ValidDocumentResponse> documents) {
	}

	/**
	 * @param expirationDate null en PROPERTY_CARD, que no vence
	 */
	@Schema(name = "ValidDocumentResponse", description = "Un documento obligatorio vigente del propietario.")
	public record ValidDocumentResponse(
			@Schema(description = "Tipo de documento.") DocumentTypeCode documentType,
			@Schema(description = "Fecha de vencimiento. Vacía en PROPERTY_CARD, que no vence.",
					example = "2027-09-30", nullable = true) LocalDate expirationDate) {
	}

}
