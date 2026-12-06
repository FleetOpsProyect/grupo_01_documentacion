package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * DTO del cuerpo de {@code POST /documents/{id}/renewals} (HU-DOC-05). document_type, owner_type y owner_id se
 * heredan del documento anterior: si vienen en la petición, Jackson los ignora sin error (criterio 1).
 *
 * <p>El formato sigue HU-DOC-01, criterio 2 (criterio 3 de esta historia). Las reglas que dependen del tipo y de las
 * fechas las valida el dominio.
 */
@Schema(name = "RenewDocumentRequest",
		description = "Datos del documento nuevo que reemplaza al anterior. El tipo y el propietario se heredan del "
				+ "documento que se renueva: si se envían, se ignoran sin error.")
public record RenewDocumentRequest(

		@Schema(description = "Número del documento nuevo. Es único por tipo entre los documentos no anulados.",
				example = "AT-1300-0099-2027")
		@NotBlank(message = "Es obligatorio")
		@Pattern(regexp = "^[A-Za-z0-9-]{5,30}$",
				message = "Debe tener entre 5 y 30 caracteres: letras, dígitos o guiones")
		String documentNumber,

		@Schema(description = "Entidad que expidió el documento nuevo.", example = "Seguros Demo S.A.")
		@NotBlank(message = "Es obligatorio")
		@Size(min = 3, max = 100, message = "Debe tener entre 3 y 100 caracteres")
		String issuingEntity,

		@Schema(description = "Fecha de inicio de vigencia del documento nuevo (YYYY-MM-DD). No puede ser posterior a "
				+ "la fecha actual.", example = "2026-10-25")
		@NotNull(message = "Es obligatoria")
		LocalDate issueDate,

		@Schema(description = "Fecha de vencimiento del documento nuevo (YYYY-MM-DD): posterior a issue_date, a la "
				+ "del documento anterior y a la fecha actual.", example = "2028-09-24")
		@NotNull(message = "Es obligatoria")
		LocalDate expirationDate,

		@Schema(description = "Categoría de la licencia: una sola, una letra mayúscula y un dígito opcional. "
				+ "Obligatoria al renovar una DRIVER_LICENSE; debe omitirse en los documentos de vehículo.",
				example = "C1", pattern = "^[A-Z][0-9]?$", nullable = true)
		@Size(max = 5, message = "No puede tener más de 5 caracteres")
		String licenseCategory) {

}
