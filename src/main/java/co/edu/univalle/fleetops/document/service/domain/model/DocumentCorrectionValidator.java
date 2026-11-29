package co.edu.univalle.fleetops.document.service.domain.model;

import java.time.LocalDate;
import java.util.regex.Pattern;

import co.edu.univalle.fleetops.document.service.domain.exception.BusinessRuleViolationException;
import co.edu.univalle.fleetops.document.service.domain.exception.InvalidCorrectionFieldException;

/**
 * Validaciones específicas para la corrección de documentos (HU-DOC-04).
 */
final class DocumentCorrectionValidator {

	private static final Pattern DOCUMENT_NUMBER_FORMAT =
			Pattern.compile("^[A-Za-z0-9-]{5,30}$");

	private static final int ISSUING_ENTITY_MIN_LENGTH = 3;

	private static final int ISSUING_ENTITY_MAX_LENGTH = 100;

	private DocumentCorrectionValidator() {
	}

	static DocumentNumber validateDocumentNumber(String value) {
		if (value == null || !DOCUMENT_NUMBER_FORMAT.matcher(value).matches()) {
			throw new InvalidCorrectionFieldException(
					"document_number",
					"Debe contener entre 5 y 30 caracteres alfanuméricos o guiones");
		}

		return new DocumentNumber(value);
	}

	static String validateIssuingEntity(String value) {
		String normalized = (value == null) ? "" : value.strip();

		if (normalized.length() < ISSUING_ENTITY_MIN_LENGTH
				|| normalized.length() > ISSUING_ENTITY_MAX_LENGTH) {
			throw new InvalidCorrectionFieldException(
					"issuing_entity",
					"Debe tener entre 3 y 100 caracteres");
		}

		return normalized;
	}

	static ValidityPeriod validateValidity(LocalDate issueDate,
										   LocalDate expirationDate, LocalDate today) {

		if (issueDate == null) {
			throw new InvalidCorrectionFieldException(
					"issue_date",
					"La fecha de emisión es obligatoria");
		}

		if (issueDate.isAfter(today)) {
			throw new BusinessRuleViolationException(
					"La fecha de emisión no puede ser futura");
		}

		if (expirationDate != null && !expirationDate.isAfter(issueDate)) {
			throw new BusinessRuleViolationException(
					"La fecha de vencimiento debe ser posterior a la fecha de emisión");
		}

		return new ValidityPeriod(issueDate, expirationDate);
	}

}
