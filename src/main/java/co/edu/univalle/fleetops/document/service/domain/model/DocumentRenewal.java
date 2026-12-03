package co.edu.univalle.fleetops.document.service.domain.model;

import java.util.Objects;

/**
 * Resultado de una renovación (HU-DOC-05): el documento anterior en REPLACED y el documento nuevo, enlazado con
 * previous_document_id. Se guardan juntos en una sola transacción (ADR-DOC-04).
 *
 * @param previousStatus estado del documento anterior antes de reemplazarlo (VALID, EXPIRING_SOON o EXPIRED)
 * @param replaced documento anterior, ya en REPLACED
 * @param renewed documento nuevo, con {@link co.edu.univalle.fleetops.document.service.domain.event.DocumentRenewed}
 * pendiente
 */
public record DocumentRenewal(DocumentStatus previousStatus, Document replaced, Document renewed) {

	public DocumentRenewal {
		Objects.requireNonNull(previousStatus, "previousStatus");
		Objects.requireNonNull(replaced, "replaced");
		Objects.requireNonNull(renewed, "renewed");
	}

}
