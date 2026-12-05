package co.edu.univalle.fleetops.document.service.domain.exception;

import java.util.Objects;

/**
 * Campo con datos inválidos durante una corrección (HU-DOC-04).
 */
public class InvalidCorrectionFieldException extends BusinessRuleViolationException {

	private static final long serialVersionUID = 1L;

	private final String field;

	private final String fieldMessage;

	public InvalidCorrectionFieldException(String field, String fieldMessage) {
		super("Los datos del documento no son válidos");
		this.field = Objects.requireNonNull(field, "field");
		this.fieldMessage = Objects.requireNonNull(fieldMessage, "fieldMessage");
	}

	public String field() {
		return this.field;
	}

	public String fieldMessage() {
		return this.fieldMessage;
	}

}
