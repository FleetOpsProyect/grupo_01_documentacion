package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.UUID;

import tools.jackson.databind.JsonNode;

import co.edu.univalle.fleetops.document.service.domain.exception.BusinessRuleViolationException;
import co.edu.univalle.fleetops.document.service.domain.exception.InvalidCorrectionFieldException;
import co.edu.univalle.fleetops.document.service.domain.model.CorrectionField;
import co.edu.univalle.fleetops.document.service.application.port.in.CorrectDocumentCommand;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentCorrection;

/**
 * Convierte el cuerpo de una petición PATCH en un comando
 * de corrección (HU-DOC-04).
 */
final class DocumentCorrectionRequestMapper {

	private static final Set<String> MODIFIABLE_FIELDS = Set.of(
			"document_number",
			"issuing_entity",
			"issue_date",
			"expiration_date",
			"license_category");

	private DocumentCorrectionRequestMapper() {
	}

	static CorrectDocumentCommand toCommand(UUID documentId, JsonNode request) {
		validateRequest(request);
		validateFields(request);

		DocumentCorrection correction = new DocumentCorrection(
				readString(request, "document_number"),
				readString(request, "issuing_entity"),
				readDate(request, "issue_date"),
				readDate(request, "expiration_date"),
				readString(request, "license_category"));

		return new CorrectDocumentCommand(documentId, correction);
	}

	private static void validateRequest(JsonNode request) {
		if (request == null || request.isNull()) {
			throw new BusinessRuleViolationException(
					"Debe proporcionar al menos un campo modificable");
		}

		if (!request.isObject()) {
			throw new BusinessRuleViolationException(
					"El cuerpo de la solicitud debe ser un objeto JSON");
		}

		if (request.isEmpty()) {
			throw new BusinessRuleViolationException(
					"Debe proporcionar al menos un campo modificable");
		}
	}

	private static void validateFields(JsonNode request) {
		if (request.has("document_type")
				|| request.has("owner_type")
				|| request.has("owner_id")) {

			throw new BusinessRuleViolationException(
					"El tipo y el propietario del documento no se pueden modificar");
		}

		for (String field : request.propertyNames()) {
			if (!MODIFIABLE_FIELDS.contains(field)) {
				throw new BusinessRuleViolationException(
						"El campo " + field + " no se puede modificar");
			}
		}
	}

	private static CorrectionField<String> readString(
			JsonNode request, String field) {

		JsonNode value = request.get(field);

		if (value == null) {
			return CorrectionField.absent();
		}

		if (value.isNull()) {
			return CorrectionField.of(null);
		}

		if (!value.isString()) {
			throw new InvalidCorrectionFieldException(
					field, "Debe ser una cadena de texto");
		}

		return CorrectionField.of(value.stringValue());
	}

	private static CorrectionField<LocalDate> readDate(
			JsonNode request, String field) {

		CorrectionField<String> text = readString(request, field);

		if (!text.present()) {
			return CorrectionField.absent();
		}

		if (text.value() == null) {
			return CorrectionField.of(null);
		}

		try {
			if (!text.value().matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
				throw new InvalidCorrectionFieldException(
						field, "Debe tener el formato YYYY-MM-DD");
			}

			return CorrectionField.of(LocalDate.parse(text.value()));
		}
		catch (DateTimeParseException ex) {
			throw new InvalidCorrectionFieldException(
					field, "Debe tener el formato YYYY-MM-DD y ser una fecha válida");
		}
	}

}
