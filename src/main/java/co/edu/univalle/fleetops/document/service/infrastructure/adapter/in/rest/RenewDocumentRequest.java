package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import java.time.LocalDate;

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
public record RenewDocumentRequest(

		@NotBlank(message = "Es obligatorio")
		@Pattern(regexp = "^[A-Za-z0-9-]{5,30}$",
				message = "Debe tener entre 5 y 30 caracteres: letras, dígitos o guiones")
		String documentNumber,

		@NotBlank(message = "Es obligatorio")
		@Size(min = 3, max = 100, message = "Debe tener entre 3 y 100 caracteres")
		String issuingEntity,

		@NotNull(message = "Es obligatoria")
		LocalDate issueDate,

		@NotNull(message = "Es obligatoria")
		LocalDate expirationDate,

		@Size(max = 5, message = "No puede tener más de 5 caracteres")
		String licenseCategory) {

}
