package co.edu.univalle.fleetops.document.service.application.service;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import co.edu.univalle.fleetops.document.service.application.port.in.DocumentView;
import co.edu.univalle.fleetops.document.service.application.port.in.RenewDocumentCommand;
import co.edu.univalle.fleetops.document.service.application.port.in.RenewDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.out.AuditLogRepository;
import co.edu.univalle.fleetops.document.service.application.port.out.BusinessClock;
import co.edu.univalle.fleetops.document.service.application.port.out.CorrelationIdProvider;
import co.edu.univalle.fleetops.document.service.application.port.out.DocumentRepository;
import co.edu.univalle.fleetops.document.service.application.port.out.DocumentTypeRepository;
import co.edu.univalle.fleetops.document.service.application.port.out.IdGenerator;
import co.edu.univalle.fleetops.document.service.application.port.out.OutboxRepository;
import co.edu.univalle.fleetops.document.service.domain.event.DomainEvent;
import co.edu.univalle.fleetops.document.service.domain.exception.BusinessRuleViolationException;
import co.edu.univalle.fleetops.document.service.domain.exception.ResourceNotFoundException;
import co.edu.univalle.fleetops.document.service.domain.model.Document;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentNumber;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentRegistration;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentRenewal;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeRules;
import co.edu.univalle.fleetops.document.service.domain.model.LicenseCategory;
import co.edu.univalle.fleetops.document.service.domain.model.ValidityPeriod;
import co.edu.univalle.fleetops.document.service.domain.service.DocumentStatusCalculator;

/**
 * Application Service: renueva un documento (HU-DOC-05).
 *
 * <p>Orden: lee el anterior bloqueando su fila (404), verifica la unicidad del número (409) y después el estado y
 * los datos en el agregado (409 y 422). Por último guarda el anterior en REPLACED, el documento nuevo, la auditoría y
 * document_renewed_event en el outbox. El bloqueo hace que, de dos renovaciones simultáneas, la segunda espere a la
 * primera y vea su resultado: el número ya usado o el anterior ya reemplazado (criterio 7). La transacción la aplica
 * un decorador de infraestructura, para que esta clase no dependa de Spring.
 */
public final class RenewDocumentService implements RenewDocumentUseCase {

	private final DocumentTypeRepository documentTypes;

	private final DocumentRepository documents;

	private final AuditLogRepository auditLog;

	private final OutboxRepository outbox;

	private final IdGenerator idGenerator;

	private final CorrelationIdProvider correlationIds;

	private final BusinessClock clock;

	private final DocumentStatusCalculator statusCalculator;

	public RenewDocumentService(DocumentTypeRepository documentTypes, DocumentRepository documents,
			AuditLogRepository auditLog, OutboxRepository outbox, IdGenerator idGenerator,
			CorrelationIdProvider correlationIds, BusinessClock clock, DocumentStatusCalculator statusCalculator) {
		this.documentTypes = Objects.requireNonNull(documentTypes, "documentTypes");
		this.documents = Objects.requireNonNull(documents, "documents");
		this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
		this.outbox = Objects.requireNonNull(outbox, "outbox");
		this.idGenerator = Objects.requireNonNull(idGenerator, "idGenerator");
		this.correlationIds = Objects.requireNonNull(correlationIds, "correlationIds");
		this.clock = Objects.requireNonNull(clock, "clock");
		this.statusCalculator = Objects.requireNonNull(statusCalculator, "statusCalculator");
	}

	@Override
	public DocumentView renew(RenewDocumentCommand command) {
		Objects.requireNonNull(command, "command");
		Document previous = this.documents.findByIdForUpdate(command.documentId())
			.orElseThrow(() -> new ResourceNotFoundException("Documento no encontrado"));
		DocumentTypeRules rules = this.documentTypes.findByCode(previous.documentType())
			.orElseThrow(() -> new BusinessRuleViolationException(
					"El tipo de documento " + previous.documentType() + " no existe en el catálogo"));
		DocumentNumber documentNumber = new DocumentNumber(command.documentNumber());
		if (this.documents.existsNotCancelledByTypeAndNumber(previous.documentType(), documentNumber)) {
			throw Document.renewalNumberConflict();
		}
		DocumentRegistration registration = new DocumentRegistration(this.idGenerator.newId(), previous.owner(),
				documentNumber, command.issuingEntity(),
				new ValidityPeriod(command.issueDate(), command.expirationDate()),
				licenseCategoryOf(command.licenseCategory()));
		LocalDate today = this.clock.today();
		DocumentRenewal renewal = previous.renew(registration, rules, this.statusCalculator, today,
				this.clock.now());

		this.documents.saveRenewal(renewal);
		UUID correlationId = this.correlationIds.currentCorrelationId().orElse(null);
		this.auditLog.recordRenewal(renewal, correlationId);
		Document renewed = renewal.renewed();
		for (DomainEvent event : renewed.pullDomainEvents()) {
			this.outbox.append(this.idGenerator.newId(), event, correlationId);
		}
		return DocumentView.of(renewed,
				this.statusCalculator.evaluate(renewed.validity().expirationDate(), today));
	}

	private static LicenseCategory licenseCategoryOf(String value) {
		return (value == null || value.isBlank()) ? null : new LicenseCategory(value);
	}

}
