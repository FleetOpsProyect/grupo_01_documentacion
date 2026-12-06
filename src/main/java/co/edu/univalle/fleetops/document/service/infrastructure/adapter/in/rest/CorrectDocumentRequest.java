package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Esquema OpenAPI del cuerpo de {@code PATCH /documents/{id}} (HU-DOC-04). <b>Solo documenta</b>: en ejecución el
 * controller recibe el cuerpo como {@code JsonNode} para distinguir un campo ausente (no se toca) de un campo en
 * {@code null} (se intenta limpiar); {@link DocumentCorrectionRequestMapper} lo interpreta.
 *
 * <p>Todos los campos son opcionales, pero debe venir al menos uno. Los campos obligatorios del documento no se
 * pueden limpiar con {@code null}. {@code document_type}, {@code owner_type}, {@code owner_id} y {@code status} no son
 * modificables: enviarlos responde 422.
 *
 * @param documentNumber nuevo número del documento
 * @param issuingEntity nueva entidad que lo expidió
 * @param issueDate nueva fecha de inicio de vigencia
 * @param expirationDate nueva fecha de vencimiento
 * @param licenseCategory nueva categoría de la licencia
 */
@Schema(name = "CorrectDocumentRequest",
		description = "Actualización parcial: envíe solo los campos que quiere corregir (al menos uno). Un campo "
				+ "ausente no se modifica.")
public record CorrectDocumentRequest(
		@Schema(description = "Número del documento: de 5 a 30 caracteres entre letras, dígitos o guiones. Debe ser "
				+ "único por tipo entre los documentos no anulados.", example = "AT-1300-0046-2026",
				pattern = "^[A-Za-z0-9-]{5,30}$") String documentNumber,
		@Schema(description = "Entidad que expidió el documento: de 3 a 100 caracteres.",
				example = "Seguros Demo S.A.S.", minLength = 3, maxLength = 100) String issuingEntity,
		@Schema(description = "Fecha de inicio de vigencia (YYYY-MM-DD). No puede ser posterior a la fecha actual.",
				example = "2026-10-01", type = "string", format = "date") String issueDate,
		@Schema(description = "Fecha de vencimiento (YYYY-MM-DD), posterior a issue_date. No se admite en "
				+ "PROPERTY_CARD, que no vence. Corregir un documento vencido a una fecha futura lo deja vigente.",
				example = "2027-10-15", type = "string", format = "date") String expirationDate,
		@Schema(description = "Categoría de la licencia: una sola, una letra mayúscula y un dígito opcional. Solo "
				+ "aplica a DRIVER_LICENSE.", example = "C1", pattern = "^[A-Z][0-9]?$") String licenseCategory) {
}
