package co.edu.univalle.fleetops.document.service.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import co.edu.univalle.fleetops.document.service.domain.event.DocumentExpired;
import co.edu.univalle.fleetops.document.service.domain.event.DocumentRegistered;
import co.edu.univalle.fleetops.document.service.domain.event.DomainEvent;
import co.edu.univalle.fleetops.document.service.domain.exception.BusinessRuleViolationException;
import co.edu.univalle.fleetops.document.service.domain.exception.InvalidCancellationReasonException;
import co.edu.univalle.fleetops.document.service.domain.exception.DomainConflictException;
import co.edu.univalle.fleetops.document.service.domain.service.DocumentStatusCalculator;
import co.edu.univalle.fleetops.document.service.domain.event.DocumentRenewed;
import co.edu.univalle.fleetops.document.service.domain.event.RenewalOrigin;

/**
 * Aggregate Root: documento legal de un vehículo o un conductor (DAS sec. 6). Es la única entidad de negocio del
 * servicio.
 *
 * <p>El registro valida las reglas que dependen del tipo (ADR-DOC-10) y calcula el estado con la regla única
 * (ADR-DOC-01). Las reglas que necesitan consultar datos externos al agregado, como la unicidad o la existencia
 * del propietario en la réplica, las valida el servicio de aplicación.
 */
public final class Document {

	static final int ISSUING_ENTITY_MAX_LENGTH = 150;

	private static final int CANCELLATION_REASON_MIN_LENGTH = 10;

	private static final int CANCELLATION_REASON_MAX_LENGTH = 200;

	private final UUID id;

	private final DocumentTypeCode documentType;

	private final OwnerRef owner;

	private final DocumentNumber documentNumber;

	private final String issuingEntity;

	private final ValidityPeriod validity;

	private final LicenseCategory licenseCategory;

	private final DocumentStatus status;

	private final Instant createdAt;

	private final Instant updatedAt;

	private final UUID previousDocumentId;

	private final String cancellationReason;

	private final Instant cancelledAt;

	private final List<DomainEvent> domainEvents = new ArrayList<>();

	private Document(DocumentRegistration registration, DocumentTypeCode documentType, String issuingEntity,
					 DocumentStatus status, Instant now) {
		this.id = registration.documentId();
		this.documentType = documentType;
		this.owner = registration.owner();
		this.documentNumber = registration.documentNumber();
		this.issuingEntity = issuingEntity;
		this.validity = registration.validity();
		this.licenseCategory = registration.licenseCategory();
		this.status = status;
		this.createdAt = now;
		this.updatedAt = now;
		this.previousDocumentId = null;
		this.cancellationReason = null;
		this.cancelledAt = null;
	}

	private Document(DocumentRegistration registration, DocumentTypeCode documentType, String issuingEntity,
					 DocumentStatus status, Instant createdAt, Instant updatedAt, UUID previousDocumentId,
					 String cancellationReason, Instant cancelledAt) {
		this.id = registration.documentId();
		this.documentType = documentType;
		this.owner = registration.owner();
		this.documentNumber = registration.documentNumber();
		this.issuingEntity = issuingEntity;
		this.validity = registration.validity();
		this.licenseCategory = registration.licenseCategory();
		this.status = status;
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
		this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
		this.previousDocumentId = previousDocumentId;
		this.cancellationReason = cancellationReason;
		this.cancelledAt = cancelledAt;
	}

	/**
	 * Registra un documento nuevo (HU-DOC-01 y HU-DOC-02) y deja pendientes sus eventos de dominio:
	 * {@link DocumentRegistered} siempre y {@link DocumentExpired} si nace vencido.
	 *
	 * @param registration datos del documento
	 * @param rules        reglas del tipo leídas del catálogo
	 * @param calculator   regla única de estado
	 * @param today        fecha de negocio
	 * @param now          instante actual en UTC
	 * @throws BusinessRuleViolationException si los datos no cumplen las reglas del tipo
	 */
	public static Document register(DocumentRegistration registration, DocumentTypeRules rules,
									DocumentStatusCalculator calculator, LocalDate today, Instant now) {
		Objects.requireNonNull(registration, "registration");
		Objects.requireNonNull(rules, "rules");
		Objects.requireNonNull(calculator, "calculator");
		Objects.requireNonNull(now, "now");
		checkTypeIsActive(rules);
		checkOwnerMatchesType(rules, registration.owner());
		checkExpirationMatchesType(rules, registration.validity());
		checkLicenseCategory(rules, registration.owner(), registration.licenseCategory());
		String issuingEntity = requireIssuingEntity(registration.issuingEntity());

		DocumentStatus status = calculator.evaluate(registration.validity().expirationDate(), today).status();
		Document document = new Document(registration, rules.code(), issuingEntity, status, now);
		document.domainEvents.add(new DocumentRegistered(document.id, document.documentType, document.owner,
				document.issuingEntity, document.validity, document.licenseCategory, status, now));
		if (status == DocumentStatus.EXPIRED) {
			document.domainEvents.add(new DocumentExpired(document.id, document.documentType, document.owner,
					document.validity.expirationDate(), now));
		}
		return document;
	}

	/**
	 * Deja pendiente {@link DocumentRenewed} por un documento anulado y vencido al que este reemplaza, para que
	 * Vehículos o Conductores levanten el bloqueo que aquel causó (O-08).
	 *
	 * @param cancelled documento anulado, del mismo propietario y tipo
	 */
	public void liftBlockOf(Document cancelled) {
		this.domainEvents.add(new DocumentRenewed(this.id, cancelled.id, RenewalOrigin.RENEWAL, this.documentType,
				this.owner, cancelled.validity.expirationDate(), this.validity.expirationDate(), this.createdAt));
	}

	public static Document reconstitute(DocumentRegistration registration, DocumentTypeCode documentType,
										DocumentStatus status, Instant createdAt, Instant updatedAt,
										UUID previousDocumentId, String cancellationReason, Instant cancelledAt) {

		Objects.requireNonNull(registration, "registration");
		Objects.requireNonNull(documentType, "documentType");
		Objects.requireNonNull(status, "status");

		return new Document(
				registration,
				documentType,
				registration.issuingEntity(),
				status,
				createdAt,
				updatedAt,
				previousDocumentId,
				cancellationReason,
				cancelledAt);
	}

	/**
	 * Anula un documento registrado por error (HU-DOC-04).
	 *
	 * @param reason motivo de anulación
	 * @param now instante actual en UTC
	 * @return documento anulado con el mismo identificador
	 */
	public Document cancel(String reason, Instant now) {
		checkModifiableState();

		String cancellationReason = requireCancellationReason(reason);

		Objects.requireNonNull(now, "now");

		DocumentRegistration registration = new DocumentRegistration(
				this.id,
				this.owner,
				this.documentNumber,
				this.issuingEntity,
				this.validity,
				this.licenseCategory);

		return Document.reconstitute(
				registration,
				this.documentType,
				DocumentStatus.CANCELLED,
				this.createdAt,
				now,
				this.previousDocumentId,
				cancellationReason,
				now);
	}

	/**
	 * Corrige parcialmente los datos de un documento (HU-DOC-04).
	 *
	 * @param correction campos que se desean corregir
	 * @param rules reglas del tipo de documento
	 * @param calculator regla única de estado
	 * @param today fecha de negocio
	 * @param now instante actual en UTC
	 * @return documento corregido con el mismo identificador
	 */
	public Document correct(DocumentCorrection correction,
							DocumentTypeRules rules,
							DocumentStatusCalculator calculator,
							LocalDate today, Instant now) {

		checkModifiableState();

		Objects.requireNonNull(correction, "correction");
		Objects.requireNonNull(rules, "rules");
		Objects.requireNonNull(calculator, "calculator");
		Objects.requireNonNull(today, "today");
		Objects.requireNonNull(now, "now");

		checkCorrectionFields(correction, rules);

		DocumentNumber correctedNumber = correction.documentNumber().present()
				? DocumentCorrectionValidator.validateDocumentNumber(
				correction.documentNumber().value())
				: this.documentNumber;

		String correctedIssuingEntity = correction.issuingEntity().present()
				? DocumentCorrectionValidator.validateIssuingEntity(
				correction.issuingEntity().value())
				: this.issuingEntity;

		ValidityPeriod correctedValidity = DocumentCorrectionValidator.validateValidity(
				correction.issueDate().resolve(this.validity.issueDate()),
				correction.expirationDate().resolve(this.validity.expirationDate()),
				today);

		LicenseCategory correctedCategory = correction.licenseCategory().present()
				? new LicenseCategory(correction.licenseCategory().value())
				: this.licenseCategory;

		checkExpirationMatchesType(rules, correctedValidity);
		checkLicenseCategory(rules, this.owner, correctedCategory);

		DocumentStatus correctedStatus = Objects.equals(
				this.validity.expirationDate(), correctedValidity.expirationDate())
				? this.status
				: calculator.evaluate(correctedValidity.expirationDate(), today).status();

		DocumentRegistration registration = new DocumentRegistration(
				this.id,
				this.owner,
				correctedNumber,
				correctedIssuingEntity,
				correctedValidity,
				correctedCategory);

		Document corrected = Document.reconstitute(
				registration,
				this.documentType,
				correctedStatus,
				this.createdAt,
				now,
				this.previousDocumentId,
				this.cancellationReason,
				this.cancelledAt);

		registerCorrectionEvents(corrected, now);

		return corrected;
	}

	/**
	 * Renueva este documento (HU-DOC-05): lo deja en REPLACED y crea el documento nuevo con previous_document_id,
	 * el mismo tipo y propietario, su estado calculado con la regla única y {@link DocumentRenewed} pendiente. Este
	 * documento no cambia; el resultado trae las dos versiones. La unicidad del número la valida antes el servicio de
	 * aplicación (criterio 6); la regla de documento activo único no aplica (criterio 3).
	 *
	 * @param registration datos del documento nuevo; su propietario es el de este documento
	 * @param rules reglas del tipo leídas del catálogo
	 * @param calculator regla única de estado
	 * @param today fecha de negocio
	 * @param now instante actual en UTC
	 * @throws DomainConflictException si este documento está REPLACED o CANCELLED (409)
	 * @throws BusinessRuleViolationException si el tipo no se renueva o los datos no cumplen sus reglas (422)
	 */
	public DocumentRenewal renew(DocumentRegistration registration, DocumentTypeRules rules,
			DocumentStatusCalculator calculator, LocalDate today, Instant now) {
		Objects.requireNonNull(registration, "registration");
		Objects.requireNonNull(rules, "rules");
		Objects.requireNonNull(calculator, "calculator");
		Objects.requireNonNull(today, "today");
		Objects.requireNonNull(now, "now");
		if (!registration.owner().equals(this.owner) || rules.code() != this.documentType) {
			throw new IllegalArgumentException("La renovación conserva el tipo y el propietario del documento");
		}
		if (!this.status.isActive()) {
			throw notRenewableStatusConflict();
		}
		checkRenewable(rules);
		checkExpirationMatchesType(rules, registration.validity());
		checkLicenseCategory(rules, this.owner, registration.licenseCategory());
		String issuingEntity = requireIssuingEntity(registration.issuingEntity());
		checkRenewalDates(registration.validity(), today);

		DocumentStatus status = calculator.evaluate(registration.validity().expirationDate(), today).status();
		Document renewed = new Document(registration, this.documentType, issuingEntity, status, now, now, this.id,
				null, null);
		renewed.domainEvents.add(new DocumentRenewed(renewed.id, this.id, RenewalOrigin.RENEWAL, this.documentType,
				this.owner, this.validity.expirationDate(), renewed.validity.expirationDate(), now));
		Document replaced = new Document(new DocumentRegistration(this.id, this.owner, this.documentNumber,
				this.issuingEntity, this.validity, this.licenseCategory), this.documentType, this.issuingEntity,
				DocumentStatus.REPLACED, this.createdAt, now, this.previousDocumentId, this.cancellationReason,
				this.cancelledAt);
		return new DocumentRenewal(this.status, replaced, renewed);
	}

	private static void checkRenewable(DocumentTypeRules rules) {
		if (rules.renewable()) {
			return;
		}
		if (rules.code() == DocumentTypeCode.PROPERTY_CARD) {
			throw new BusinessRuleViolationException("La tarjeta de propiedad no se renueva");
		}
		throw new BusinessRuleViolationException("El tipo de documento " + rules.code() + " no se renueva");
	}

	private void checkRenewalDates(ValidityPeriod validity, LocalDate today) {
		if (validity.issueDate().isAfter(today)) {
			throw new BusinessRuleViolationException("La fecha de emisión no puede ser futura");
		}
		if (!validity.expirationDate().isAfter(this.validity.expirationDate())) {
			throw new BusinessRuleViolationException(
					"La nueva fecha de vencimiento debe ser posterior a la del documento anterior");
		}
		if (!validity.expirationDate().isAfter(today)) {
			throw new BusinessRuleViolationException("La nueva fecha de vencimiento debe ser futura");
		}
	}

	private static void checkTypeIsActive(DocumentTypeRules rules) {
		if (!rules.active()) {
			throw new BusinessRuleViolationException("El tipo de documento " + rules.code() + " no está habilitado");
		}
	}

	private static void checkOwnerMatchesType(DocumentTypeRules rules, OwnerRef owner) {
		if (rules.ownerType() != owner.ownerType()) {
			throw new BusinessRuleViolationException("El tipo de documento no corresponde al tipo de propietario");
		}
	}

	private static void checkExpirationMatchesType(DocumentTypeRules rules, ValidityPeriod validity) {
		if (rules.hasExpiration() && !validity.hasExpiration()) {
			throw new BusinessRuleViolationException("expiration_date es obligatoria para el tipo " + rules.code());
		}
		if (!rules.hasExpiration() && validity.hasExpiration()) {
			throw new BusinessRuleViolationException(
					"El tipo " + rules.code() + " no tiene vencimiento: expiration_date debe ir vacía");
		}
	}

	private static void checkLicenseCategory(DocumentTypeRules rules, OwnerRef owner,
											 LicenseCategory licenseCategory) {
		if (owner.ownerType() == OwnerType.DRIVER && licenseCategory == null) {
			throw new BusinessRuleViolationException("license_category es obligatoria para el tipo " + rules.code());
		}
		if (owner.ownerType() == OwnerType.VEHICLE && licenseCategory != null) {
			throw new BusinessRuleViolationException(
					"license_category solo aplica a la licencia de conducción, no al tipo " + rules.code());
		}
	}

	private void checkModifiableState() {
		if (!this.status.isActive()) {
			throw new DomainConflictException(
					"El documento no se puede modificar en su estado actual");
		}
	}

	private void checkCorrectionFields(DocumentCorrection correction,
									   DocumentTypeRules rules) {

		if (rules.code() != this.documentType) {
			throw new IllegalArgumentException(
					"Las reglas no corresponden al tipo del documento");
		}

		if (!correction.hasChanges()) {
			throw new BusinessRuleViolationException(
					"Debe proporcionar al menos un campo modificable");
		}

		if (!rules.hasExpiration() && correction.expirationDate().present()) {
			throw new BusinessRuleViolationException(
					"El tipo " + rules.code() + " no admite expiration_date");
		}

		if (this.documentType != DocumentTypeCode.DRIVER_LICENSE
				&& correction.licenseCategory().present()) {
			throw new BusinessRuleViolationException(
					"license_category solo aplica a la licencia de conducción");
		}
	}

	private void registerCorrectionEvents(Document corrected, Instant now) {

		if (this.status == corrected.status) {
			return;
		}

		if (this.status == DocumentStatus.EXPIRED) {
			corrected.domainEvents.add(new DocumentRenewed(
					corrected.id,
					this.id,
					RenewalOrigin.CORRECTION,
					corrected.documentType,
					corrected.owner,
					this.validity.expirationDate(),
					corrected.validity.expirationDate(),
					now));
		}
		else if (corrected.status == DocumentStatus.EXPIRED) {
			corrected.domainEvents.add(new DocumentExpired(
					corrected.id,
					corrected.documentType,
					corrected.owner,
					corrected.validity.expirationDate(),
					now));
		}
	}

	private static String requireIssuingEntity(String issuingEntity) {
		if (issuingEntity == null || issuingEntity.isBlank()) {
			throw new BusinessRuleViolationException("issuing_entity es obligatoria");
		}
		String value = issuingEntity.strip();
		if (value.length() > ISSUING_ENTITY_MAX_LENGTH) {
			throw new BusinessRuleViolationException(
					"issuing_entity no puede tener más de " + ISSUING_ENTITY_MAX_LENGTH + " caracteres");
		}
		return value;
	}

	private static String requireCancellationReason(String reason) {
		String value = (reason == null) ? "" : reason.strip();

		if (value.length() < CANCELLATION_REASON_MIN_LENGTH
				|| value.length() > CANCELLATION_REASON_MAX_LENGTH) {
			throw new InvalidCancellationReasonException();
		}

		return value;
	}

	/**
	 * Conflicto por un segundo documento activo del mismo tipo para el propietario (ADR-DOC-11). Lo usan la
	 * validación del servicio de aplicación y la traducción del índice único, para que ambos respondan igual.
	 *
	 * @param documentType tipo del documento que se intenta registrar
	 */
	public static DomainConflictException activeDocumentConflict(DocumentTypeCode documentType) {
		Objects.requireNonNull(documentType, "documentType");
		if (documentType == DocumentTypeCode.DRIVER_LICENSE) {
			return new DomainConflictException("El conductor ya tiene una licencia vigente; use la renovación");
		}
		return new DomainConflictException(
				"El propietario ya tiene un documento " + documentType + " activo. Para cambiarlo use la renovación");
	}

	/**
	 * Conflicto de una renovación cuyo document_number ya usa otro documento no anulado del mismo tipo (HU-DOC-05,
	 * criterios 6 y 7). Lo usan la validación del servicio y la traducción del índice único.
	 */
	public static DomainConflictException renewalNumberConflict() {
		return new DomainConflictException("Ya existe un documento con ese tipo y número");
	}

	/**
	 * Conflicto de una renovación sobre un documento REPLACED o CANCELLED (HU-DOC-05, criterio 6).
	 */
	public static DomainConflictException notRenewableStatusConflict() {
		return new DomainConflictException("Solo se pueden renovar documentos vigentes, por vencer o vencidos");
	}

	/**
	 * Entrega los eventos pendientes y los descarta del agregado, para que se registren una sola vez en el outbox.
	 */
	public List<DomainEvent> pullDomainEvents() {
		List<DomainEvent> events = List.copyOf(this.domainEvents);
		this.domainEvents.clear();
		return events;
	}

	public UUID id() {
		return this.id;
	}

	public DocumentTypeCode documentType() {
		return this.documentType;
	}

	public OwnerRef owner() {
		return this.owner;
	}

	public DocumentNumber documentNumber() {
		return this.documentNumber;
	}

	public String issuingEntity() {
		return this.issuingEntity;
	}

	public ValidityPeriod validity() {
		return this.validity;
	}

	/**
	 * Categoría de la licencia; vacía en los documentos de vehículo.
	 */
	public LicenseCategory licenseCategory() {
		return this.licenseCategory;
	}

	/**
	 * Estado guardado al registrar. Las consultas lo recalculan con la fecha actual (ADR-DOC-01).
	 */
	public DocumentStatus status() {
		return this.status;
	}

	public Instant createdAt() {
		return this.createdAt;
	}

	public Instant updatedAt() {
		return this.updatedAt;
	}

	public UUID previousDocumentId() {
		return this.previousDocumentId;
	}

	public String cancellationReason() {
		return this.cancellationReason;
	}

	public Instant cancelledAt() {
		return this.cancelledAt;
	}

}
