package co.edu.univalle.fleetops.document.service.domain.event;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerRef;

/**
 * Un documento recuperó o renovó su vigencia, o reemplazó a uno anulado que ya había vencido (O-08):
 * {@code document_renewed_event} (HU-DOC-01, HU-DOC-02, HU-DOC-04 y HU-DOC-05).
 *
 * @param documentId documento resultante
 * @param previousDocumentId documento anterior
 * @param origin origen de la renovación
 * @param documentType tipo de documento
 * @param owner propietario del documento
 * @param previousExpirationDate fecha de vencimiento anterior
 * @param newExpirationDate nueva fecha de vencimiento
 * @param occurredAt instante de la operación, en UTC
 */
public record DocumentRenewed(
		UUID documentId,
		UUID previousDocumentId,
		RenewalOrigin origin,
		DocumentTypeCode documentType,
		OwnerRef owner,
		LocalDate previousExpirationDate,
		LocalDate newExpirationDate,
		Instant occurredAt) implements DomainEvent {

	public DocumentRenewed {
		Objects.requireNonNull(documentId, "documentId");
		Objects.requireNonNull(previousDocumentId, "previousDocumentId");
		Objects.requireNonNull(origin, "origin");
		Objects.requireNonNull(documentType, "documentType");
		Objects.requireNonNull(owner, "owner");
		Objects.requireNonNull(previousExpirationDate, "previousExpirationDate");
		Objects.requireNonNull(newExpirationDate, "newExpirationDate");
		Objects.requireNonNull(occurredAt, "occurredAt");
	}

}
