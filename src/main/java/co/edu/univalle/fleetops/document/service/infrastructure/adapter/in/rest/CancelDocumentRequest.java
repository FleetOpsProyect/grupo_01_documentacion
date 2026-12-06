package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Cuerpo de la petición REST para anular un documento (HU-DOC-04).
 *
 * @param reason motivo de anulación
 */
@Schema(name = "CancelDocumentRequest", description = "Motivo por el que se anula el documento.")
public record CancelDocumentRequest(
		@Schema(description = "Motivo de la anulación, de 10 a 200 caracteres. Queda en la auditoría.",
				example = "Se registró con la placa de otro vehículo", minLength = 10, maxLength = 200,
				requiredMode = Schema.RequiredMode.REQUIRED) String reason) {

}
