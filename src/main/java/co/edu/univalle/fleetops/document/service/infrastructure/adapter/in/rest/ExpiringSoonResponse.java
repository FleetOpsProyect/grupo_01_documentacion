package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import co.edu.univalle.fleetops.document.service.application.port.in.ExpiringSoonView;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentStatus;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;

/**
 * Respuesta JSON de GET /documents/expiring-soon (HU-DOC-08). Los campos sin valor se envían como null.
 */
@Schema(name = "ExpiringSoonResponse", description = "Documentos que vencen dentro del horizonte pedido, con la "
		+ "placa o el nombre del propietario, y los datos de paginación.")
public record ExpiringSoonResponse(
		@Schema(description = "Horizonte aplicado, en días.", example = "30") int horizonDays,
		@Schema(description = "Fecha de negocio (America/Bogota) con la que se evaluó.",
				example = "2026-12-06") LocalDate evaluatedOn,
		@Schema(description = "Documentos de la página, del que vence primero al que vence después; vacío si no hay "
				+ "resultados.") List<ExpiringDocumentResponse> content,
		@Schema(description = "Número de página, desde 0.", example = "0") int page,
		@Schema(description = "Elementos por página (1 a 100).", example = "20") int size,
		@Schema(description = "Total de resultados, sumando todas las páginas.", example = "2") long totalElements,
		@Schema(description = "Total de páginas.", example = "1") int totalPages) {

	static ExpiringSoonResponse of(ExpiringSoonView view) {
		List<ExpiringDocumentResponse> content = view.documents()
			.content()
			.stream()
			.map(document -> new ExpiringDocumentResponse(document.documentId(), document.documentType(),
					document.ownerType(), document.ownerId(), document.documentNumber(), document.licensePlate(),
					document.fullName(), document.expirationDate(), document.daysRemaining(), document.status()))
			.toList();
		return new ExpiringSoonResponse(view.horizonDays(), view.evaluatedOn(), content, view.documents().page(),
				view.documents().size(), view.documents().totalElements(), view.documents().totalPages());
	}

	@Schema(name = "ExpiringDocumentResponse", description = "Un documento próximo a vencer.")
	public record ExpiringDocumentResponse(
			@Schema(description = "Identificador del documento.",
					example = "019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f") UUID documentId,
			@Schema(description = "Tipo de documento. Nunca PROPERTY_CARD: no vence.") DocumentTypeCode documentType,
			@Schema(description = "Tipo de propietario.") OwnerType ownerType,
			@Schema(description = "Vehículo o conductor al que pertenece.",
					example = "01960000-0000-7000-8000-000000000001") UUID ownerId,
			@Schema(description = "Número del documento.", example = "RTM-554433") String documentNumber,
			@Schema(description = "Placa del vehículo, de la réplica local. Vacía si el propietario es un conductor.",
					example = "ABC123", nullable = true) String licensePlate,
			@Schema(description = "Nombre del conductor, de la réplica local. Vacío si el propietario es un vehículo.",
					example = "Conductor Demo Activo", nullable = true) String fullName,
			@Schema(description = "Fecha de vencimiento.", example = "2026-12-20") LocalDate expirationDate,
			@Schema(description = "Días hasta el vencimiento, de 0 en adelante.", example = "14") Integer daysRemaining,
			@Schema(description = "Estado calculado con la fecha actual.") DocumentStatus status) {
	}

}
