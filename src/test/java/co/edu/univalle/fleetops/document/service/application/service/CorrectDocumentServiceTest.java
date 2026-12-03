package co.edu.univalle.fleetops.document.service.application.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import co.edu.univalle.fleetops.document.service.application.port.in.CorrectDocumentCommand;
import co.edu.univalle.fleetops.document.service.application.port.in.DocumentView;
import co.edu.univalle.fleetops.document.service.application.port.out.AuditLogRepository;
import co.edu.univalle.fleetops.document.service.application.port.out.BusinessClock;
import co.edu.univalle.fleetops.document.service.application.port.out.CorrelationIdProvider;
import co.edu.univalle.fleetops.document.service.application.port.out.DocumentRepository;
import co.edu.univalle.fleetops.document.service.application.port.out.DocumentTypeRepository;
import co.edu.univalle.fleetops.document.service.application.port.out.IdGenerator;
import co.edu.univalle.fleetops.document.service.application.port.out.IssuedAlertRepository;
import co.edu.univalle.fleetops.document.service.application.port.out.OutboxRepository;
import co.edu.univalle.fleetops.document.service.domain.model.CorrectionField;
import co.edu.univalle.fleetops.document.service.domain.model.Document;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentCorrection;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentNumber;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentRegistration;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentStatus;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeRules;
import co.edu.univalle.fleetops.document.service.domain.model.LicenseCategory;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerRef;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;
import co.edu.univalle.fleetops.document.service.domain.model.ValidityPeriod;
import co.edu.univalle.fleetops.document.service.domain.service.DocumentStatusCalculator;
import co.edu.univalle.fleetops.document.service.domain.event.DocumentExpired;
import co.edu.univalle.fleetops.document.service.domain.event.DocumentRenewed;
import co.edu.univalle.fleetops.document.service.domain.event.RenewalOrigin;
import co.edu.univalle.fleetops.document.service.domain.exception.BusinessRuleViolationException;
import co.edu.univalle.fleetops.document.service.domain.exception.DomainConflictException;
import co.edu.univalle.fleetops.document.service.domain.exception.InvalidCorrectionFieldException;
import co.edu.univalle.fleetops.document.service.domain.exception.ResourceNotFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

@ExtendWith(MockitoExtension.class)
class CorrectDocumentServiceTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 10, 26);

	private static final Instant NOW =
			Instant.parse("2026-10-26T15:04:05Z");

	private static final Instant CREATED =
			Instant.parse("2026-10-01T15:04:05Z");

	private static final UUID DOCUMENT_ID =
			UUID.fromString("019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f");

	private static final UUID PREVIOUS_DOCUMENT_ID =
			UUID.fromString("01960000-0000-7000-8000-000000000002");

	private static final UUID CORRELATION_ID =
			UUID.fromString("6f1c2b7e-3d4a-4b5c-9d6e-7f8a9b0c1d2e");

	private static final UUID EVENT_ID =
			UUID.fromString("01960000-0000-7000-8000-000000000003");

	private static final OwnerRef VEHICLE = new OwnerRef(
			OwnerType.VEHICLE,
			UUID.fromString("01960000-0000-7000-8000-000000000001"));

	private static final OwnerRef DRIVER = new OwnerRef(
			OwnerType.DRIVER,
			UUID.fromString("01960000-0000-7000-8000-000000000101"));

	private static final DocumentTypeRules SOAT_RULES =
			new DocumentTypeRules(DocumentTypeCode.SOAT,
					OwnerType.VEHICLE, true, true, true, true);

	private static final DocumentTypeRules PROPERTY_CARD_RULES =
			new DocumentTypeRules(DocumentTypeCode.PROPERTY_CARD,
					OwnerType.VEHICLE, false, true, false, true);

	private static final DocumentTypeRules LICENSE_RULES =
			new DocumentTypeRules(DocumentTypeCode.DRIVER_LICENSE,
					OwnerType.DRIVER, true, true, true, true);

	@Mock
	private DocumentTypeRepository documentTypes;

	@Mock
	private DocumentRepository documents;

	@Mock
	private IssuedAlertRepository issuedAlerts;

	@Mock
	private AuditLogRepository auditLog;

	@Mock
	private OutboxRepository outbox;

	@Mock
	private IdGenerator idGenerator;

	@Mock
	private CorrelationIdProvider correlationIds;

	@Mock
	private BusinessClock clock;

	private CorrectDocumentService service;

	@BeforeEach
	void setUp() {
		this.service = new CorrectDocumentService(
				this.documentTypes,
				this.documents,
				this.issuedAlerts,
				this.auditLog,
				this.outbox,
				this.idGenerator,
				this.correlationIds,
				this.clock,
				new DocumentStatusCalculator(30));
	}

	private static Document document(DocumentTypeRules rules,
									 DocumentStatus status, LocalDate expirationDate) {

		OwnerRef owner = (rules.ownerType() == OwnerType.DRIVER)
				? DRIVER : VEHICLE;

		LicenseCategory category = (rules.code() == DocumentTypeCode.DRIVER_LICENSE)
				? new LicenseCategory("C1") : null;

		DocumentRegistration registration = new DocumentRegistration(
				DOCUMENT_ID,
				owner,
				new DocumentNumber("DOC-12345"),
				"Entidad Original",
				new ValidityPeriod(TODAY.minusDays(365), expirationDate),
				category);

		return Document.reconstitute(
				registration,
				rules.code(),
				status,
				CREATED,
				CREATED,
				PREVIOUS_DOCUMENT_ID,
				null,
				null);
	}

	private void givenDocumentAndRules(Document previous,
									   DocumentTypeRules rules) {

		given(this.documents.findByIdForUpdate(DOCUMENT_ID))
				.willReturn(Optional.of(previous));

		given(this.documentTypes.findByCode(rules.code()))
				.willReturn(Optional.of(rules));
	}

	private void givenTheClock() {
		given(this.clock.today()).willReturn(TODAY);
		given(this.clock.now()).willReturn(NOW);
	}

	private static CorrectDocumentCommand command(
			DocumentCorrection correction) {

		return new CorrectDocumentCommand(DOCUMENT_ID, correction);
	}

	private Document captureUpdatedDocument() {
		ArgumentCaptor<Document> captor =
				ArgumentCaptor.forClass(Document.class);

		verify(this.documents).updateCorrection(captor.capture());

		return captor.getValue();
	}

	@Test
	void should_correct_issuing_entity_without_resetting_alerts_or_storing_events() {
		// Arrange
		Document previous = document(
				SOAT_RULES, DocumentStatus.VALID, TODAY.plusDays(365));

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		given(this.correlationIds.currentCorrelationId())
				.willReturn(Optional.of(CORRELATION_ID));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.of("Entidad Corregida"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		// Act
		DocumentView view = this.service.correct(command(correction));

		// Assert
		Document corrected = captureUpdatedDocument();

		assertThat(corrected.id()).isEqualTo(DOCUMENT_ID);
		assertThat(corrected.issuingEntity()).isEqualTo("Entidad Corregida");
		assertThat(corrected.status()).isEqualTo(DocumentStatus.VALID);
		assertThat(corrected.updatedAt()).isEqualTo(NOW);

		assertThat(previous.issuingEntity()).isEqualTo("Entidad Original");
		assertThat(previous.updatedAt()).isEqualTo(CREATED);

		assertThat(view.documentId()).isEqualTo(DOCUMENT_ID);
		assertThat(view.issuingEntity()).isEqualTo("Entidad Corregida");
		assertThat(view.status()).isEqualTo(DocumentStatus.VALID);
		assertThat(view.daysRemaining()).isEqualTo(365);
		assertThat(view.previousDocumentId()).isEqualTo(PREVIOUS_DOCUMENT_ID);
		assertThat(view.createdAt()).isEqualTo(CREATED);
		assertThat(view.updatedAt()).isEqualTo(NOW);

		verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		verify(this.auditLog)
				.recordCorrection(previous, corrected, CORRELATION_ID);

		verifyNoMoreInteractions(this.documents, this.auditLog);

		verifyNoInteractions(
				this.issuedAlerts, this.outbox, this.idGenerator);
	}

	@Test
	void should_correct_document_number_when_new_number_is_available() {
		// Arrange
		Document previous = document(
				SOAT_RULES, DocumentStatus.VALID, TODAY.plusDays(365));

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		DocumentNumber newNumber = new DocumentNumber("DOC-98765");

		given(this.documents.existsNotCancelledByTypeAndNumber(
				DocumentTypeCode.SOAT, newNumber))
				.willReturn(false);

		given(this.correlationIds.currentCorrelationId())
				.willReturn(Optional.of(CORRELATION_ID));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("DOC-98765"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		// Act
		DocumentView view = this.service.correct(command(correction));

		// Assert
		ArgumentCaptor<Document> captor =
				ArgumentCaptor.forClass(Document.class);

		InOrder ordered = inOrder(
				this.documents, this.documentTypes,
				this.correlationIds, this.auditLog);

		ordered.verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		ordered.verify(this.documentTypes).findByCode(DocumentTypeCode.SOAT);

		ordered.verify(this.documents)
				.existsNotCancelledByTypeAndNumber(
						DocumentTypeCode.SOAT, newNumber);

		ordered.verify(this.documents).updateCorrection(captor.capture());

		Document corrected = captor.getValue();

		ordered.verify(this.correlationIds).currentCorrelationId();

		ordered.verify(this.auditLog)
				.recordCorrection(previous, corrected, CORRELATION_ID);

		assertThat(corrected.documentNumber()).isEqualTo(newNumber);

		assertThat(previous.documentNumber().value())
				.isEqualTo("DOC-12345");

		assertThat(view.documentNumber()).isEqualTo("DOC-98765");
		assertThat(view.documentId()).isEqualTo(DOCUMENT_ID);
		assertThat(view.daysRemaining()).isEqualTo(365);

		verifyNoMoreInteractions(
				this.documents, this.documentTypes,
				this.correlationIds, this.auditLog);

		verifyNoInteractions(
				this.issuedAlerts, this.outbox, this.idGenerator);
	}

	@Test
	void should_skip_uniqueness_check_when_document_number_is_unchanged() {
		// Arrange
		Document previous = document(
				SOAT_RULES, DocumentStatus.VALID, TODAY.plusDays(365));

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		given(this.correlationIds.currentCorrelationId())
				.willReturn(Optional.of(CORRELATION_ID));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("DOC-12345"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		// Act
		DocumentView view = this.service.correct(command(correction));

		// Assert
		Document corrected = captureUpdatedDocument();

		assertThat(corrected.documentNumber())
				.isEqualTo(previous.documentNumber());

		assertThat(view.documentNumber()).isEqualTo("DOC-12345");
		assertThat(view.updatedAt()).isEqualTo(NOW);

		verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		verify(this.auditLog)
				.recordCorrection(previous, corrected, CORRELATION_ID);

		verifyNoMoreInteractions(this.documents, this.auditLog);

		verifyNoInteractions(
				this.issuedAlerts, this.outbox, this.idGenerator);
	}

	@Test
	void should_correct_driver_license_category() {
		// Arrange
		Document previous = document(
				LICENSE_RULES, DocumentStatus.VALID, TODAY.plusDays(365));

		givenDocumentAndRules(previous, LICENSE_RULES);
		givenTheClock();

		given(this.correlationIds.currentCorrelationId())
				.willReturn(Optional.of(CORRELATION_ID));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of("B2"));

		// Act
		DocumentView view = this.service.correct(command(correction));

		// Assert
		Document corrected = captureUpdatedDocument();

		assertThat(previous.licenseCategory().value()).isEqualTo("C1");
		assertThat(corrected.licenseCategory().value()).isEqualTo("B2");

		assertThat(view.documentType())
				.isEqualTo(DocumentTypeCode.DRIVER_LICENSE);

		assertThat(view.ownerType()).isEqualTo(OwnerType.DRIVER);
		assertThat(view.ownerId()).isEqualTo(DRIVER.ownerId());
		assertThat(view.licenseCategory()).isEqualTo("B2");
		assertThat(view.daysRemaining()).isEqualTo(365);

		verify(this.documentTypes)
				.findByCode(DocumentTypeCode.DRIVER_LICENSE);

		verify(this.auditLog)
				.recordCorrection(previous, corrected, CORRELATION_ID);

		verifyNoInteractions(
				this.issuedAlerts, this.outbox, this.idGenerator);
	}

	@Test
	void should_correct_property_card_without_expiration_or_correlation() {
		// Arrange
		Document previous = document(
				PROPERTY_CARD_RULES, DocumentStatus.VALID, null);

		givenDocumentAndRules(previous, PROPERTY_CARD_RULES);
		givenTheClock();

		given(this.correlationIds.currentCorrelationId())
				.willReturn(Optional.empty());

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.of("Entidad de Transito"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		// Act
		DocumentView view = this.service.correct(command(correction));

		// Assert
		Document corrected = captureUpdatedDocument();

		assertThat(corrected.validity().expirationDate()).isNull();
		assertThat(corrected.licenseCategory()).isNull();

		assertThat(view.documentType())
				.isEqualTo(DocumentTypeCode.PROPERTY_CARD);

		assertThat(view.status()).isEqualTo(DocumentStatus.VALID);
		assertThat(view.expirationDate()).isNull();
		assertThat(view.daysRemaining()).isNull();
		assertThat(view.licenseCategory()).isNull();

		assertThat(view.issuingEntity()).isEqualTo("Entidad de Transito");

		verify(this.auditLog)
				.recordCorrection(previous, corrected, null);

		verifyNoInteractions(
				this.issuedAlerts, this.outbox, this.idGenerator);
	}

	@Test
	void should_return_effective_status_without_changing_persisted_status() {
		// Arrange
		Document previous = document(
				SOAT_RULES, DocumentStatus.VALID, TODAY.minusDays(1));

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		given(this.correlationIds.currentCorrelationId())
				.willReturn(Optional.of(CORRELATION_ID));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.of("Entidad Corregida"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		// Act
		DocumentView view = this.service.correct(command(correction));

		// Assert
		Document corrected = captureUpdatedDocument();

		assertThat(previous.status()).isEqualTo(DocumentStatus.VALID);
		assertThat(corrected.status()).isEqualTo(DocumentStatus.VALID);

		assertThat(view.status()).isEqualTo(DocumentStatus.EXPIRED);
		assertThat(view.daysRemaining()).isEqualTo(-1);
		assertThat(view.expirationDate()).isEqualTo(TODAY.minusDays(1));

		assertThat(view.issuingEntity()).isEqualTo("Entidad Corregida");

		verify(this.auditLog)
				.recordCorrection(previous, corrected, CORRELATION_ID);

		verifyNoInteractions(
				this.issuedAlerts, this.outbox, this.idGenerator);
	}

	@ParameterizedTest
	@CsvSource({
			"365, VALID",
			"15, EXPIRING_SOON"
	})
	void should_reset_alerts_and_store_renewed_event_when_document_recovers_validity(
			int correctedDays, DocumentStatus expectedStatus) {

		// Arrange
		LocalDate originalExpiration = TODAY.minusDays(30);
		LocalDate correctedExpiration = TODAY.plusDays(correctedDays);

		Document previous = document(
				SOAT_RULES, DocumentStatus.EXPIRED, originalExpiration);

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		given(this.correlationIds.currentCorrelationId())
				.willReturn(Optional.of(CORRELATION_ID));

		given(this.idGenerator.newId()).willReturn(EVENT_ID);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(correctedExpiration),
				CorrectionField.absent());

		// Act
		DocumentView view = this.service.correct(command(correction));

		// Assert
		ArgumentCaptor<Document> captor =
				ArgumentCaptor.forClass(Document.class);

		InOrder ordered = inOrder(
				this.documents, this.documentTypes, this.issuedAlerts,
				this.correlationIds, this.auditLog, this.idGenerator,
				this.outbox);

		ordered.verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		ordered.verify(this.documentTypes).findByCode(DocumentTypeCode.SOAT);

		ordered.verify(this.documents).updateCorrection(captor.capture());

		Document corrected = captor.getValue();

		ordered.verify(this.issuedAlerts).reset(DOCUMENT_ID);

		ordered.verify(this.correlationIds).currentCorrelationId();

		ordered.verify(this.auditLog)
				.recordCorrection(previous, corrected, CORRELATION_ID);

		ordered.verify(this.idGenerator).newId();

		ordered.verify(this.outbox).append(
				EVENT_ID,
				new DocumentRenewed(
						DOCUMENT_ID,
						DOCUMENT_ID,
						RenewalOrigin.CORRECTION,
						DocumentTypeCode.SOAT,
						VEHICLE,
						originalExpiration,
						correctedExpiration,
						NOW),
				CORRELATION_ID);

		assertThat(corrected.status()).isEqualTo(expectedStatus);

		assertThat(corrected.validity().expirationDate())
				.isEqualTo(correctedExpiration);

		assertThat(previous.status()).isEqualTo(DocumentStatus.EXPIRED);

		assertThat(previous.validity().expirationDate())
				.isEqualTo(originalExpiration);

		assertThat(view.documentId()).isEqualTo(DOCUMENT_ID);
		assertThat(view.status()).isEqualTo(expectedStatus);
		assertThat(view.daysRemaining()).isEqualTo(correctedDays);
		assertThat(view.expirationDate()).isEqualTo(correctedExpiration);

		assertThat(view.previousDocumentId())
				.isEqualTo(PREVIOUS_DOCUMENT_ID);

		assertThat(corrected.pullDomainEvents()).isEmpty();

		verifyNoMoreInteractions(
				this.documents, this.documentTypes, this.issuedAlerts,
				this.correlationIds, this.auditLog, this.idGenerator,
				this.outbox);
	}

	@ParameterizedTest
	@CsvSource({
			"VALID, 365",
			"EXPIRING_SOON, 15"
	})
	void should_reset_alerts_and_store_expired_event_when_document_loses_validity(
			DocumentStatus originalStatus, int originalDays) {

		// Arrange
		LocalDate originalExpiration = TODAY.plusDays(originalDays);
		LocalDate correctedExpiration = TODAY.minusDays(1);

		Document previous = document(
				SOAT_RULES, originalStatus, originalExpiration);

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		given(this.correlationIds.currentCorrelationId())
				.willReturn(Optional.of(CORRELATION_ID));

		given(this.idGenerator.newId()).willReturn(EVENT_ID);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(correctedExpiration),
				CorrectionField.absent());

		// Act
		DocumentView view = this.service.correct(command(correction));

		// Assert
		ArgumentCaptor<Document> captor =
				ArgumentCaptor.forClass(Document.class);

		InOrder ordered = inOrder(
				this.documents, this.issuedAlerts, this.auditLog,
				this.idGenerator, this.outbox);

		ordered.verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		ordered.verify(this.documents).updateCorrection(captor.capture());

		Document corrected = captor.getValue();

		ordered.verify(this.issuedAlerts).reset(DOCUMENT_ID);

		ordered.verify(this.auditLog)
				.recordCorrection(previous, corrected, CORRELATION_ID);

		ordered.verify(this.idGenerator).newId();

		ordered.verify(this.outbox).append(
				EVENT_ID,
				new DocumentExpired(
						DOCUMENT_ID,
						DocumentTypeCode.SOAT,
						VEHICLE,
						correctedExpiration,
						NOW),
				CORRELATION_ID);

		assertThat(corrected.status()).isEqualTo(DocumentStatus.EXPIRED);

		assertThat(corrected.validity().expirationDate())
				.isEqualTo(correctedExpiration);

		assertThat(previous.status()).isEqualTo(originalStatus);

		assertThat(view.status()).isEqualTo(DocumentStatus.EXPIRED);
		assertThat(view.daysRemaining()).isEqualTo(-1);
		assertThat(view.expirationDate()).isEqualTo(correctedExpiration);

		assertThat(corrected.pullDomainEvents()).isEmpty();

		verifyNoMoreInteractions(
				this.documents, this.issuedAlerts, this.auditLog,
				this.idGenerator, this.outbox);
	}

	@ParameterizedTest
	@CsvSource({
			"VALID, 365, 180, VALID",
			"VALID, 365, 15, EXPIRING_SOON",
			"EXPIRING_SOON, 15, 365, VALID",
			"EXPIRING_SOON, 15, 10, EXPIRING_SOON",
			"EXPIRED, -30, -1, EXPIRED"
	})
	void should_reset_alerts_without_storing_events_for_other_transitions(
			DocumentStatus originalStatus, int originalDays,
			int correctedDays, DocumentStatus expectedStatus) {

		// Arrange
		Document previous = document(
				SOAT_RULES, originalStatus, TODAY.plusDays(originalDays));

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		given(this.correlationIds.currentCorrelationId())
				.willReturn(Optional.of(CORRELATION_ID));

		LocalDate correctedExpiration = TODAY.plusDays(correctedDays);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(correctedExpiration),
				CorrectionField.absent());

		// Act
		DocumentView view = this.service.correct(command(correction));

		// Assert
		ArgumentCaptor<Document> captor =
				ArgumentCaptor.forClass(Document.class);

		InOrder ordered = inOrder(
				this.documents, this.issuedAlerts, this.auditLog);

		ordered.verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		ordered.verify(this.documents).updateCorrection(captor.capture());

		Document corrected = captor.getValue();

		ordered.verify(this.issuedAlerts).reset(DOCUMENT_ID);

		ordered.verify(this.auditLog)
				.recordCorrection(previous, corrected, CORRELATION_ID);

		assertThat(corrected.status()).isEqualTo(expectedStatus);

		assertThat(corrected.validity().expirationDate())
				.isEqualTo(correctedExpiration);

		assertThat(view.status()).isEqualTo(expectedStatus);
		assertThat(view.daysRemaining()).isEqualTo(correctedDays);
		assertThat(view.expirationDate()).isEqualTo(correctedExpiration);

		verifyNoInteractions(this.outbox, this.idGenerator);

		verifyNoMoreInteractions(
				this.documents, this.issuedAlerts, this.auditLog);
	}

	@Test
	void should_not_reset_alerts_when_expiration_date_is_unchanged() {
		// Arrange
		LocalDate expirationDate = TODAY.plusDays(15);

		Document previous = document(
				SOAT_RULES, DocumentStatus.EXPIRING_SOON, expirationDate);

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		given(this.correlationIds.currentCorrelationId())
				.willReturn(Optional.of(CORRELATION_ID));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(expirationDate),
				CorrectionField.absent());

		// Act
		DocumentView view = this.service.correct(command(correction));

		// Assert
		Document corrected = captureUpdatedDocument();

		assertThat(corrected.validity().expirationDate())
				.isEqualTo(expirationDate);

		assertThat(corrected.status())
				.isEqualTo(DocumentStatus.EXPIRING_SOON);

		assertThat(view.expirationDate()).isEqualTo(expirationDate);
		assertThat(view.daysRemaining()).isEqualTo(15);
		assertThat(view.updatedAt()).isEqualTo(NOW);

		verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		verify(this.auditLog)
				.recordCorrection(previous, corrected, CORRELATION_ID);

		verifyNoMoreInteractions(this.documents, this.auditLog);

		verifyNoInteractions(
				this.issuedAlerts, this.outbox, this.idGenerator);
	}

	@Test
	void should_store_renewed_event_without_correlation_id() {
		// Arrange
		LocalDate originalExpiration = TODAY.minusDays(30);
		LocalDate correctedExpiration = TODAY.plusDays(365);

		Document previous = document(
				SOAT_RULES, DocumentStatus.EXPIRED, originalExpiration);

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		given(this.correlationIds.currentCorrelationId())
				.willReturn(Optional.empty());

		given(this.idGenerator.newId()).willReturn(EVENT_ID);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(correctedExpiration),
				CorrectionField.absent());

		// Act
		DocumentView view = this.service.correct(command(correction));

		// Assert
		Document corrected = captureUpdatedDocument();

		verify(this.issuedAlerts).reset(DOCUMENT_ID);

		verify(this.auditLog)
				.recordCorrection(previous, corrected, null);

		verify(this.idGenerator).newId();

		verify(this.outbox).append(
				EVENT_ID,
				new DocumentRenewed(
						DOCUMENT_ID,
						DOCUMENT_ID,
						RenewalOrigin.CORRECTION,
						DocumentTypeCode.SOAT,
						VEHICLE,
						originalExpiration,
						correctedExpiration,
						NOW),
				null);

		verify(this.correlationIds).currentCorrelationId();

		assertThat(view.status()).isEqualTo(DocumentStatus.VALID);
		assertThat(view.daysRemaining()).isEqualTo(365);

		verifyNoMoreInteractions(
				this.auditLog, this.outbox, this.idGenerator,
				this.correlationIds, this.issuedAlerts);
	}

	@Test
	void should_reject_correction_when_document_does_not_exist() {
		// Arrange
		given(this.documents.findByIdForUpdate(DOCUMENT_ID))
				.willReturn(Optional.empty());

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("DOC-98765"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		// Act and Assert
		assertThatExceptionOfType(ResourceNotFoundException.class)
				.isThrownBy(() -> this.service.correct(command(correction)))
				.withMessage("Documento no encontrado");

		verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		verifyNoMoreInteractions(this.documents);

		verifyNoInteractions(
				this.documentTypes, this.issuedAlerts,
				this.auditLog, this.outbox,
				this.idGenerator, this.correlationIds, this.clock);
	}

	@Test
	void should_reject_correction_when_document_type_is_missing() {
		// Arrange
		Document previous = document(
				SOAT_RULES, DocumentStatus.VALID, TODAY.plusDays(365));

		given(this.documents.findByIdForUpdate(DOCUMENT_ID))
				.willReturn(Optional.of(previous));

		given(this.documentTypes.findByCode(DocumentTypeCode.SOAT))
				.willReturn(Optional.empty());

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("DOC-98765"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		// Act and Assert
		assertThatExceptionOfType(BusinessRuleViolationException.class)
				.isThrownBy(() -> this.service.correct(command(correction)))
				.withMessage("El tipo de documento SOAT no existe en el catálogo");

		verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		verify(this.documentTypes).findByCode(DocumentTypeCode.SOAT);

		verifyNoMoreInteractions(this.documents, this.documentTypes);

		verifyNoInteractions(
				this.issuedAlerts, this.auditLog, this.outbox,
				this.idGenerator, this.correlationIds, this.clock);
	}

	@Test
	void should_reject_correction_when_new_document_number_is_reserved() {
		// Arrange
		Document previous = document(
				SOAT_RULES, DocumentStatus.VALID, TODAY.plusDays(365));

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		DocumentNumber newNumber = new DocumentNumber("DOC-98765");

		given(this.documents.existsNotCancelledByTypeAndNumber(
				DocumentTypeCode.SOAT, newNumber))
				.willReturn(true);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("DOC-98765"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(TODAY.minusDays(1)),
				CorrectionField.absent());

		// Act and Assert
		assertThatExceptionOfType(DomainConflictException.class)
				.isThrownBy(() -> this.service.correct(command(correction)))
				.withMessage("Ya existe un documento con ese tipo y número");

		InOrder ordered = inOrder(this.documents, this.documentTypes);

		ordered.verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		ordered.verify(this.documentTypes).findByCode(DocumentTypeCode.SOAT);

		ordered.verify(this.documents)
				.existsNotCancelledByTypeAndNumber(
						DocumentTypeCode.SOAT, newNumber);

		assertThat(previous.documentNumber().value())
				.isEqualTo("DOC-12345");

		assertThat(previous.status()).isEqualTo(DocumentStatus.VALID);

		assertThat(previous.validity().expirationDate())
				.isEqualTo(TODAY.plusDays(365));

		assertThat(previous.pullDomainEvents()).isEmpty();

		verifyNoMoreInteractions(this.documents, this.documentTypes);

		verifyNoInteractions(
				this.issuedAlerts, this.auditLog, this.outbox,
				this.idGenerator, this.correlationIds);
	}

	@ParameterizedTest
	@EnumSource(value = DocumentStatus.class,
			names = {"REPLACED", "CANCELLED"})
	void should_reject_correction_when_document_has_terminal_status(
			DocumentStatus status) {

		// Arrange
		Document previous = document(
				SOAT_RULES, status, TODAY.plusDays(365));

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("DOC-98765"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		// Act and Assert
		assertThatExceptionOfType(DomainConflictException.class)
				.isThrownBy(() -> this.service.correct(command(correction)))
				.withMessage("El documento no se puede modificar en su estado actual");

		assertThat(previous.status()).isEqualTo(status);

		assertThat(previous.documentNumber().value())
				.isEqualTo("DOC-12345");

		verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		verify(this.documentTypes).findByCode(DocumentTypeCode.SOAT);

		verifyNoMoreInteractions(this.documents, this.documentTypes);

		verifyNoInteractions(
				this.issuedAlerts, this.auditLog, this.outbox,
				this.idGenerator, this.correlationIds);
	}

	@Test
	void should_reject_correction_without_modifiable_fields() {
		// Arrange
		Document previous = document(
				SOAT_RULES, DocumentStatus.VALID, TODAY.plusDays(365));

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		// Act and Assert
		assertThatExceptionOfType(BusinessRuleViolationException.class)
				.isThrownBy(() -> this.service.correct(command(correction)))
				.withMessage("Debe proporcionar al menos un campo modificable");

		verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		verifyNoMoreInteractions(this.documents);

		verifyNoInteractions(
				this.issuedAlerts, this.auditLog, this.outbox,
				this.idGenerator, this.correlationIds);
	}

	@Test
	void should_reject_correction_with_invalid_document_number() {
		// Arrange
		Document previous = document(
				SOAT_RULES, DocumentStatus.VALID, TODAY.plusDays(365));

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("AB"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		// Act and Assert
		assertThatExceptionOfType(InvalidCorrectionFieldException.class)
				.isThrownBy(() -> this.service.correct(command(correction)))
				.withMessage("Los datos del documento no son válidos")
				.satisfies(ex -> {
					assertThat(ex.field()).isEqualTo("document_number");

					assertThat(ex.fieldMessage()).isEqualTo(
							"Debe contener entre 5 y 30 caracteres alfanuméricos o guiones");
				});

		verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		verifyNoMoreInteractions(this.documents);

		verifyNoInteractions(
				this.issuedAlerts, this.auditLog, this.outbox,
				this.idGenerator, this.correlationIds);
	}

	@Test
	void should_reject_expiration_date_correction_for_property_card() {
		// Arrange
		Document previous = document(
				PROPERTY_CARD_RULES, DocumentStatus.VALID, null);

		givenDocumentAndRules(previous, PROPERTY_CARD_RULES);
		givenTheClock();

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(TODAY.plusDays(365)),
				CorrectionField.absent());

		// Act and Assert
		assertThatExceptionOfType(BusinessRuleViolationException.class)
				.isThrownBy(() -> this.service.correct(command(correction)))
				.withMessage("El tipo PROPERTY_CARD no admite expiration_date");

		assertThat(previous.validity().expirationDate()).isNull();

		verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		verifyNoMoreInteractions(this.documents);

		verifyNoInteractions(
				this.issuedAlerts, this.auditLog, this.outbox,
				this.idGenerator, this.correlationIds);
	}

	@Test
	void should_reject_null_command() {
		// Act and Assert
		assertThatNullPointerException()
				.isThrownBy(() -> this.service.correct(null))
				.withMessage("command");

		verifyNoInteractions(
				this.documents, this.documentTypes,
				this.issuedAlerts, this.auditLog, this.outbox,
				this.idGenerator, this.correlationIds, this.clock);
	}

	private static CorrectDocumentCommand renewalCorrectionCommand() {
		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(TODAY.plusDays(365)),
				CorrectionField.absent());

		return command(correction);
	}

	@Test
	void should_stop_correction_when_document_update_fails() {
		// Arrange
		Document previous = document(
				SOAT_RULES, DocumentStatus.EXPIRED, TODAY.minusDays(30));

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		DocumentNumber newNumber = new DocumentNumber("DOC-98765");

		given(this.documents.existsNotCancelledByTypeAndNumber(
				DocumentTypeCode.SOAT, newNumber))
				.willReturn(false);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("DOC-98765"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(TODAY.plusDays(365)),
				CorrectionField.absent());

		DomainConflictException failure = new DomainConflictException(
				"Ya existe un documento con ese tipo y número");

		doThrow(failure).when(this.documents)
				.updateCorrection(any(Document.class));

		// Act and Assert
		assertThatExceptionOfType(DomainConflictException.class)
				.isThrownBy(() -> this.service.correct(command(correction)))
				.isSameAs(failure);

		verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		verify(this.documents).existsNotCancelledByTypeAndNumber(
				DocumentTypeCode.SOAT, newNumber);

		verify(this.documents).updateCorrection(any(Document.class));

		verifyNoMoreInteractions(this.documents);

		verifyNoInteractions(
				this.issuedAlerts, this.auditLog, this.outbox,
				this.idGenerator, this.correlationIds);

		assertThat(previous.status()).isEqualTo(DocumentStatus.EXPIRED);

		assertThat(previous.documentNumber().value())
				.isEqualTo("DOC-12345");
	}

	@Test
	void should_stop_correction_when_alert_reset_fails() {
		// Arrange
		Document previous = document(
				SOAT_RULES, DocumentStatus.EXPIRED, TODAY.minusDays(30));

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		IllegalStateException failure = new IllegalStateException(
				"No fue posible reiniciar las alertas");

		doThrow(failure).when(this.issuedAlerts).reset(DOCUMENT_ID);

		// Act and Assert
		assertThatExceptionOfType(IllegalStateException.class)
				.isThrownBy(() -> this.service.correct(renewalCorrectionCommand()))
				.isSameAs(failure);

		InOrder ordered = inOrder(this.documents, this.issuedAlerts);

		ordered.verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		ordered.verify(this.documents).updateCorrection(any(Document.class));

		ordered.verify(this.issuedAlerts).reset(DOCUMENT_ID);

		verifyNoMoreInteractions(this.documents, this.issuedAlerts);

		verifyNoInteractions(
				this.auditLog, this.outbox,
				this.idGenerator, this.correlationIds);
	}

	@Test
	void should_stop_correction_when_audit_registration_fails() {
		// Arrange
		Document previous = document(
				SOAT_RULES, DocumentStatus.EXPIRED, TODAY.minusDays(30));

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		given(this.correlationIds.currentCorrelationId())
				.willReturn(Optional.of(CORRELATION_ID));

		IllegalStateException failure = new IllegalStateException(
				"No fue posible registrar la auditoría");

		doThrow(failure).when(this.auditLog)
				.recordCorrection(eq(previous), any(Document.class),
						eq(CORRELATION_ID));

		// Act and Assert
		assertThatExceptionOfType(IllegalStateException.class)
				.isThrownBy(() -> this.service.correct(renewalCorrectionCommand()))
				.isSameAs(failure);

		InOrder ordered = inOrder(
				this.documents, this.issuedAlerts,
				this.correlationIds, this.auditLog);

		ordered.verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		ordered.verify(this.documents).updateCorrection(any(Document.class));

		ordered.verify(this.issuedAlerts).reset(DOCUMENT_ID);

		ordered.verify(this.correlationIds).currentCorrelationId();

		ordered.verify(this.auditLog)
				.recordCorrection(eq(previous), any(Document.class),
						eq(CORRELATION_ID));

		verifyNoMoreInteractions(
				this.documents, this.issuedAlerts,
				this.correlationIds, this.auditLog);

		verifyNoInteractions(this.outbox, this.idGenerator);
	}

	@Test
	void should_stop_correction_when_event_id_generation_fails() {
		// Arrange
		Document previous = document(
				SOAT_RULES, DocumentStatus.EXPIRED, TODAY.minusDays(30));

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		given(this.correlationIds.currentCorrelationId())
				.willReturn(Optional.of(CORRELATION_ID));

		IllegalStateException failure = new IllegalStateException(
				"No fue posible generar el identificador del evento");

		given(this.idGenerator.newId()).willThrow(failure);

		// Act and Assert
		assertThatExceptionOfType(IllegalStateException.class)
				.isThrownBy(() -> this.service.correct(renewalCorrectionCommand()))
				.isSameAs(failure);

		InOrder ordered = inOrder(
				this.documents, this.issuedAlerts,
				this.auditLog, this.idGenerator);

		ordered.verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		ordered.verify(this.documents).updateCorrection(any(Document.class));

		ordered.verify(this.issuedAlerts).reset(DOCUMENT_ID);

		ordered.verify(this.auditLog)
				.recordCorrection(eq(previous), any(Document.class),
						eq(CORRELATION_ID));

		ordered.verify(this.idGenerator).newId();

		verifyNoMoreInteractions(
				this.documents, this.issuedAlerts,
				this.auditLog, this.idGenerator);

		verifyNoInteractions(this.outbox);
	}

	@Test
	void should_propagate_failure_when_storing_event_in_outbox() {
		// Arrange
		LocalDate originalExpiration = TODAY.minusDays(30);
		LocalDate correctedExpiration = TODAY.plusDays(365);

		Document previous = document(
				SOAT_RULES, DocumentStatus.EXPIRED, originalExpiration);

		givenDocumentAndRules(previous, SOAT_RULES);
		givenTheClock();

		given(this.correlationIds.currentCorrelationId())
				.willReturn(Optional.of(CORRELATION_ID));

		given(this.idGenerator.newId()).willReturn(EVENT_ID);

		DocumentRenewed expectedEvent = new DocumentRenewed(
				DOCUMENT_ID,
				DOCUMENT_ID,
				RenewalOrigin.CORRECTION,
				DocumentTypeCode.SOAT,
				VEHICLE,
				originalExpiration,
				correctedExpiration,
				NOW);

		IllegalStateException failure = new IllegalStateException(
				"No fue posible almacenar el evento");

		doThrow(failure).when(this.outbox)
				.append(EVENT_ID, expectedEvent, CORRELATION_ID);

		// Act and Assert
		assertThatExceptionOfType(IllegalStateException.class)
				.isThrownBy(() -> this.service.correct(renewalCorrectionCommand()))
				.isSameAs(failure);

		InOrder ordered = inOrder(
				this.documents, this.issuedAlerts,
				this.auditLog, this.idGenerator, this.outbox);

		ordered.verify(this.documents).findByIdForUpdate(DOCUMENT_ID);

		ordered.verify(this.documents).updateCorrection(any(Document.class));

		ordered.verify(this.issuedAlerts).reset(DOCUMENT_ID);

		ordered.verify(this.auditLog)
				.recordCorrection(eq(previous), any(Document.class),
						eq(CORRELATION_ID));

		ordered.verify(this.idGenerator).newId();

		ordered.verify(this.outbox)
				.append(EVENT_ID, expectedEvent, CORRELATION_ID);

		verifyNoMoreInteractions(
				this.documents, this.issuedAlerts,
				this.auditLog, this.idGenerator, this.outbox);
	}

}
