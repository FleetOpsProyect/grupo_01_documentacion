package co.edu.univalle.fleetops.document.service.application.service;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import co.edu.univalle.fleetops.document.service.application.port.in.CorrectDocumentCommand;
import co.edu.univalle.fleetops.document.service.application.port.in.CorrectDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.DocumentView;
import co.edu.univalle.fleetops.document.service.application.port.out.AuditLogRepository;
import co.edu.univalle.fleetops.document.service.application.port.out.BusinessClock;
import co.edu.univalle.fleetops.document.service.application.port.out.CorrelationIdProvider;
import co.edu.univalle.fleetops.document.service.application.port.out.DocumentRepository;
import co.edu.univalle.fleetops.document.service.application.port.out.DocumentTypeRepository;
import co.edu.univalle.fleetops.document.service.application.port.out.IdGenerator;
import co.edu.univalle.fleetops.document.service.application.port.out.IssuedAlertRepository;
import co.edu.univalle.fleetops.document.service.application.port.out.OutboxRepository;
import co.edu.univalle.fleetops.document.service.domain.event.DomainEvent;
import co.edu.univalle.fleetops.document.service.domain.exception.BusinessRuleViolationException;
import co.edu.univalle.fleetops.document.service.domain.exception.DomainConflictException;
import co.edu.univalle.fleetops.document.service.domain.exception.ResourceNotFoundException;
import co.edu.univalle.fleetops.document.service.domain.model.Document;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeRules;
import co.edu.univalle.fleetops.document.service.domain.service.DocumentStatusCalculator;

/**
 * Application Service: corrige un documento existente (HU-DOC-04).
 *
 * La transacción es responsabilidad de un decorador de infraestructura.
 */
public final class CorrectDocumentService implements CorrectDocumentUseCase {

	private final DocumentTypeRepository documentTypes;

	private final DocumentRepository documents;

	private final IssuedAlertRepository issuedAlerts;

	private final AuditLogRepository auditLog;

	private final OutboxRepository outbox;

	private final IdGenerator idGenerator;

	private final CorrelationIdProvider correlationIds;

	private final BusinessClock clock;

	private final DocumentStatusCalculator statusCalculator;

	public CorrectDocumentService(
			DocumentTypeRepository documentTypes,
			DocumentRepository documents,
			IssuedAlertRepository issuedAlerts,
			AuditLogRepository auditLog,
			OutboxRepository outbox,
			IdGenerator idGenerator,
			CorrelationIdProvider correlationIds,
			BusinessClock clock,
			DocumentStatusCalculator statusCalculator) {

		this.documentTypes = Objects.requireNonNull(documentTypes, "documentTypes");
		this.documents = Objects.requireNonNull(documents, "documents");
		this.issuedAlerts = Objects.requireNonNull(issuedAlerts, "issuedAlerts");
		this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
		this.outbox = Objects.requireNonNull(outbox, "outbox");
		this.idGenerator = Objects.requireNonNull(idGenerator, "idGenerator");
		this.correlationIds = Objects.requireNonNull(correlationIds, "correlationIds");
		this.clock = Objects.requireNonNull(clock, "clock");
		this.statusCalculator = Objects.requireNonNull(statusCalculator, "statusCalculator");
	}

	@Override
	public DocumentView correct(CorrectDocumentCommand command) {
		Objects.requireNonNull(command, "command");

		Document previous = this.documents.findByIdForUpdate(command.documentId())
				.orElseThrow(() -> new ResourceNotFoundException(
						"Documento no encontrado"));

		DocumentTypeRules rules = this.documentTypes.findByCode(previous.documentType())
				.orElseThrow(() -> new BusinessRuleViolationException(
						"El tipo de documento " + previous.documentType()
								+ " no existe en el catálogo"));

		LocalDate today = this.clock.today();

		Document corrected = previous.correct(
				command.correction(),
				rules,
				this.statusCalculator,
				today,
				this.clock.now());

		checkNumberUniqueness(previous, corrected);

		this.documents.updateCorrection(corrected);

		resetAlertsIfExpirationChanged(previous, corrected);

		UUID correlationId = this.correlationIds.currentCorrelationId().orElse(null);

		this.auditLog.recordCorrection(previous, corrected, correlationId);

		for (DomainEvent event : corrected.pullDomainEvents()) {
			this.outbox.append(this.idGenerator.newId(), event, correlationId);
		}

		return DocumentView.of(corrected,
				this.statusCalculator.evaluate(
						corrected.validity().expirationDate(), today));
	}

	private void checkNumberUniqueness(Document previous, Document corrected) {
		if (previous.documentNumber().equals(corrected.documentNumber())) {
			return;
		}

		if (this.documents.existsNotCancelledByTypeAndNumber(
				corrected.documentType(), corrected.documentNumber())) {

			throw new DomainConflictException(
					"Ya existe un documento con ese tipo y número");
		}
	}

	private void resetAlertsIfExpirationChanged(
			Document previous, Document corrected) {

		if (!Objects.equals(
				previous.validity().expirationDate(),
				corrected.validity().expirationDate())) {

			this.issuedAlerts.reset(corrected.id());
		}
	}

}
