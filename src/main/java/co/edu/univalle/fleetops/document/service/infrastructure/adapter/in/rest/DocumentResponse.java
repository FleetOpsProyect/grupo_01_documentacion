package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import co.edu.univalle.fleetops.document.service.domain.model.DocumentStatus;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;

/**
 * DTO de respuesta de un documento (DAS sec. 7, hoja «Endpoints»). Los campos vacíos viajan como {@code null}.
 *
 * <p>previous_document_id, cancellation_reason y cancelled_at forman parte del contrato, pero siempre van vacíos
 * hasta implementar la renovación (HU-DOC-05) y la anulación (HU-DOC-04).
 */
@Schema(name = "DocumentResponse", description = "Un documento con su estado y sus días restantes calculados con la "
		+ "fecha actual (America/Bogota), no con la última vez que se guardó.")
public record DocumentResponse(
		@Schema(description = "Identificador del documento (UUID versión 7).",
				example = "019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f") UUID documentId,
		@Schema(description = "Tipo de documento.") DocumentTypeCode documentType,
		@Schema(description = "Tipo de propietario.") OwnerType ownerType,
		@Schema(description = "Vehículo o conductor al que pertenece.",
				example = "01960000-0000-7000-8000-000000000001") UUID ownerId,
		@Schema(description = "Número del documento, completo.", example = "AT-1300-0045-2026") String documentNumber,
		@Schema(description = "Entidad que expidió el documento.", example = "Seguros Demo S.A.") String issuingEntity,
		@Schema(description = "Fecha de inicio de vigencia.", example = "2026-10-01") LocalDate issueDate,
		@Schema(description = "Fecha de vencimiento. Vacía en PROPERTY_CARD, que no vence.", example = "2027-09-30",
				nullable = true) LocalDate expirationDate,
		@Schema(description = "Categoría de la licencia. Solo en DRIVER_LICENSE.", example = "C1",
				nullable = true) String licenseCategory,
		@Schema(description = "Estado calculado con la fecha actual. VALID, EXPIRING_SOON y EXPIRED dependen de las "
				+ "fechas; REPLACED y CANCELLED son finales.") DocumentStatus status,
		@Schema(description = "Días hasta el vencimiento; negativo si ya venció. Vacío si el documento no vence "
				+ "(PROPERTY_CARD) o está REPLACED o CANCELLED.",
						example = "298", nullable = true) Integer daysRemaining,
		@Schema(description = "Documento al que reemplaza, si es una renovación.",
				example = "019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f", nullable = true) UUID previousDocumentId,
		@Schema(description = "Motivo de la anulación. Solo en documentos CANCELLED.",
				example = "Se registró con la placa de otro vehículo", nullable = true) String cancellationReason,
		@Schema(description = "Momento de la anulación (ISO 8601, -05:00). Solo en documentos CANCELLED.",
				example = "2026-12-06T11:10:00-05:00", nullable = true) Instant cancelledAt,
		@Schema(description = "Momento de creación (ISO 8601, -05:00).",
				example = "2026-12-06T10:22:38.127143-05:00") Instant createdAt,
		@Schema(description = "Momento de la última modificación (ISO 8601, -05:00).",
				example = "2026-12-06T10:22:38.127143-05:00") Instant updatedAt) {

}
