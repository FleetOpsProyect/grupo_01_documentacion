package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import java.time.LocalDate;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;

/**
 * DTO del cuerpo de {@code POST /documents} (DAS sec. 7, hoja «Endpoints» del documento de endpoints). Los nombres
 * viajan en snake_case por la estrategia global de Jackson.
 *
 * <p>Aquí solo se valida el formato (422 con detalle por campo). Las reglas que dependen del tipo, como la fecha de
 * vencimiento obligatoria o la categoría de la licencia, las valida el dominio.
 */
@Schema(name = "RegisterDocumentRequest",
		description = "Datos del documento que se registra. Las reglas dependen del tipo: SOAT, TECHNICAL_INSPECTION y "
				+ "DRIVER_LICENSE exigen expiration_date; PROPERTY_CARD no vence y no la admite; DRIVER_LICENSE exige "
				+ "license_category y los demás tipos no la admiten.")
public record RegisterDocumentRequest(

		@Schema(description = "Tipo de documento.", implementation = DocumentTypeCode.class)
		@NotBlank(message = "Es obligatorio")
		@Pattern(regexp = "SOAT|TECHNICAL_INSPECTION|PROPERTY_CARD|DRIVER_LICENSE",
				message = "Debe ser SOAT, TECHNICAL_INSPECTION, PROPERTY_CARD o DRIVER_LICENSE")
		String documentType,

		@Schema(description = "Tipo de propietario. Debe corresponder al tipo de documento: VEHICLE para SOAT, "
				+ "TECHNICAL_INSPECTION y PROPERTY_CARD; DRIVER para DRIVER_LICENSE.",
				implementation = OwnerType.class)
		@NotBlank(message = "Es obligatorio")
		@Pattern(regexp = "VEHICLE|DRIVER", message = "Debe ser VEHICLE o DRIVER")
		String ownerType,

		@Schema(description = "Identificador del vehículo o del conductor. Debe existir y estar activo en la réplica "
				+ "local (se alimenta con los eventos de Vehículos y Conductores).",
				example = "01960000-0000-7000-8000-000000000001")
		@NotNull(message = "Es obligatorio")
		UUID ownerId,

		@Schema(description = "Número del documento. Es único por tipo entre los documentos no anulados: uno "
				+ "CANCELLED libera su número. En las licencias es un dato personal: se enmascara en los logs y nunca "
				+ "viaja en los eventos.", example = "AT-1300-0045-2026")
		@NotBlank(message = "Es obligatorio")
		@Size(max = 50, message = "No puede tener más de 50 caracteres")
		String documentNumber,

		@Schema(description = "Entidad que expidió el documento.", example = "Seguros Demo S.A.")
		@NotBlank(message = "Es obligatorio")
		@Size(max = 150, message = "No puede tener más de 150 caracteres")
		String issuingEntity,

		@Schema(description = "Fecha de inicio de vigencia (YYYY-MM-DD).", example = "2026-10-01")
		@NotNull(message = "Es obligatoria")
		LocalDate issueDate,

		@Schema(description = "Fecha de vencimiento (YYYY-MM-DD), posterior a issue_date. Obligatoria en SOAT, "
				+ "TECHNICAL_INSPECTION y DRIVER_LICENSE; debe omitirse en PROPERTY_CARD, que no vence.",
				example = "2027-09-30", nullable = true)
		LocalDate expirationDate,

		@Schema(description = "Categoría de la licencia: una sola, una letra mayúscula y un dígito opcional. "
				+ "Obligatoria en DRIVER_LICENSE; debe omitirse en los documentos de vehículo.",
				example = "C1", pattern = "^[A-Z][0-9]?$", nullable = true)
		@Size(max = 5, message = "No puede tener más de 5 caracteres")
		String licenseCategory) {

}
