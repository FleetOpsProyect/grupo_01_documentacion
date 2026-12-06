package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import co.edu.univalle.fleetops.document.service.domain.model.DocumentStatus;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;

@Schema(name = "ComplianceResponse", description = "Si un vehículo o un conductor cumple con su documentación "
		+ "obligatoria, y qué le falta.")
public record ComplianceResponse(
		@Schema(description = "Tipo de propietario consultado.") OwnerType ownerType,
		@Schema(description = "Propietario consultado.",
				example = "01960000-0000-7000-8000-000000000001") UUID ownerId,
		@Schema(description = "Fecha de negocio (America/Bogota) con la que se evaluó.",
				example = "2026-12-06") LocalDate evaluatedOn,
		@Schema(description = "true si tiene toda su documentación obligatoria vigente: un vehículo, SOAT y "
				+ "TECHNICAL_INSPECTION en VALID o EXPIRING_SOON y PROPERTY_CARD en VALID; un conductor, su "
				+ "DRIVER_LICENSE en VALID o EXPIRING_SOON.") boolean compliant,
		@Schema(description = "Documentos activos del propietario.") List<ComplianceDocumentResponse> documents,
		@Schema(description = "Tipos obligatorios sin un documento vigente, ya sea porque no se registraron o porque "
				+ "están vencidos.") List<DocumentTypeCode> missingDocuments) {

	@Schema(name = "ComplianceDocumentResponse", description = "Un documento activo del propietario.")
	public record ComplianceDocumentResponse(
			@Schema(description = "Identificador del documento.",
					example = "019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f") UUID documentId,
			@Schema(description = "Tipo de documento.") DocumentTypeCode documentType,
			@Schema(description = "Estado calculado con la fecha actual.") DocumentStatus status,
			@Schema(description = "Fecha de vencimiento. Vacía en PROPERTY_CARD.", example = "2027-09-30",
					nullable = true) LocalDate expirationDate,
			@Schema(description = "Días hasta el vencimiento; negativo si ya venció. Vacío si no vence.",
					example = "298", nullable = true) Integer daysRemaining) {
	}

}
