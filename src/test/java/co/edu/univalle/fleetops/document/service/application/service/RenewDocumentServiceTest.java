package co.edu.univalle.fleetops.document.service.application.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import co.edu.univalle.fleetops.document.service.application.port.in.DocumentView;
import co.edu.univalle.fleetops.document.service.application.port.in.RenewDocumentCommand;
import co.edu.univalle.fleetops.document.service.application.port.out.AuditLogRepository;
import co.edu.univalle.fleetops.document.service.application.port.out.BusinessClock;
import co.edu.univalle.fleetops.document.service.application.port.out.CorrelationIdProvider;
import co.edu.univalle.fleetops.document.service.application.port.out.DocumentRepository;
import co.edu.univalle.fleetops.document.service.application.port.out.DocumentTypeRepository;
import co.edu.univalle.fleetops.document.service.application.port.out.IdGenerator;
import co.edu.univalle.fleetops.document.service.application.port.out.OutboxRepository;
import co.edu.univalle.fleetops.document.service.domain.event.DocumentRenewed;
import co.edu.univalle.fleetops.document.service.domain.event.RenewalOrigin;
import co.edu.univalle.fleetops.document.service.domain.exception.BusinessRuleViolationException;
import co.edu.univalle.fleetops.document.service.domain.exception.DomainConflictException;
import co.edu.univalle.fleetops.document.service.domain.exception.ResourceNotFoundException;
import co.edu.univalle.fleetops.document.service.domain.model.Document;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentNumber;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentRegistration;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentRenewal;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentStatus;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeRules;
import co.edu.univalle.fleetops.document.service.domain.model.LicenseCategory;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerRef;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;
import co.edu.univalle.fleetops.document.service.domain.model.ValidityPeriod;
import co.edu.univalle.fleetops.document.service.domain.service.DocumentStatusCalculator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class RenewDocumentServiceTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 10, 26);

	private static final Instant NOW = Instant.parse("2026-10-26T15:04:05Z");

	private static final UUID PREVIOUS_ID = UUID.fromString("019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f");

	private static final UUID RENEWED_ID = UUID.fromString("019a3b10-2c4d-7e5f-8a6b-7c8d9e0f1a2b");

	private static final UUID EVENT_ID = UUID.fromString("019a3b10-2c4d-7e5f-8a6b-00000000e001");

	private static final UUID CORRELATION_ID = UUID.fromString("6f1c2b7e-3d4a-4b5c-9d6e-7f8a9b0c1d2e");

	private static final OwnerRef VEHICLE = new OwnerRef(OwnerType.VEHICLE,
			UUID.fromString("01960000-0000-7000-8000-000000000001"));

	private static final DocumentTypeRules SOAT_RULES = new DocumentTypeRules(DocumentTypeCode.SOAT,
			OwnerType.VEHICLE, true, true, true, true);

	private static final LocalDate PREVIOUS_EXPIRATION = LocalDate.of(2027, 9, 30);

	@Mock
	private DocumentTypeRepository documentTypes;

	@Mock
	private DocumentRepository documents;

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

	private RenewDocumentService service;

	@BeforeEach
	void setUp() {
		this.service = new RenewDocumentService(this.documentTypes, this.documents, this.auditLog, this.outbox,
				this.idGenerator, this.correlationIds, this.clock, new DocumentStatusCalculator(30));
	}

	@Test
	void should_replace_the_previous_document_and_store_the_new_one_with_audit_and_renewed_event() {
		// Arrange
		givenThePrevious(DocumentStatus.VALID);
		given(this.documentTypes.findByCode(DocumentTypeCode.SOAT)).willReturn(Optional.of(SOAT_RULES));
		given(this.idGenerator.newId()).willReturn(RENEWED_ID, EVENT_ID);
		givenTheClock();
		given(this.correlationIds.currentCorrelationId()).willReturn(Optional.of(CORRELATION_ID));

		// Act
		DocumentView view = this.service.renew(command("AT-1300-0099-2027", null));

		// Assert (criterios 1, 8 y 9)
		ArgumentCaptor<DocumentRenewal> renewal = ArgumentCaptor.forClass(DocumentRenewal.class);
		InOrder order = inOrder(this.documents, this.auditLog, this.outbox);
		order.verify(this.documents).findByIdForUpdate(PREVIOUS_ID);
		order.verify(this.documents).existsNotCancelledByTypeAndNumber(eq(DocumentTypeCode.SOAT),
				eq(new DocumentNumber("AT-1300-0099-2027")));
		order.verify(this.documents).saveRenewal(renewal.capture());
		order.verify(this.auditLog).recordRenewal(renewal.getValue(), CORRELATION_ID);
		order.verify(this.outbox).append(EVENT_ID, new DocumentRenewed(RENEWED_ID, PREVIOUS_ID,
				RenewalOrigin.RENEWAL, DocumentTypeCode.SOAT, VEHICLE, PREVIOUS_EXPIRATION, LocalDate.of(2028, 9, 24),
				NOW), CORRELATION_ID);
		assertThat(renewal.getValue().replaced().status()).isEqualTo(DocumentStatus.REPLACED);
		assertThat(view.documentId()).isEqualTo(RENEWED_ID);
		assertThat(view.previousDocumentId()).isEqualTo(PREVIOUS_ID);
		assertThat(view.ownerId()).isEqualTo(VEHICLE.ownerId());
		assertThat(view.status()).isEqualTo(DocumentStatus.VALID);
		assertThat(view.daysRemaining()).isEqualTo(699);
		// No aplica la regla de documento activo único (criterio 3)
		verify(this.documents, never()).existsActiveByOwnerAndType(any(), any());
	}

	@Test
	void should_store_audit_and_event_without_correlation_and_ignore_a_blank_category() {
		// Arrange
		givenThePrevious(DocumentStatus.EXPIRED);
		given(this.documentTypes.findByCode(DocumentTypeCode.SOAT)).willReturn(Optional.of(SOAT_RULES));
		given(this.idGenerator.newId()).willReturn(RENEWED_ID, EVENT_ID);
		givenTheClock();
		given(this.correlationIds.currentCorrelationId()).willReturn(Optional.empty());

		// Act
		DocumentView view = this.service.renew(command("AT-1300-0099-2027", "  "));

		// Assert
		assertThat(view.licenseCategory()).isNull();
		verify(this.auditLog).recordRenewal(any(DocumentRenewal.class), isNull());
		verify(this.outbox).append(eq(EVENT_ID), any(DocumentRenewed.class), isNull());
	}

	@Test
	void should_renew_a_driver_license_with_its_category() {
		// Arrange
		OwnerRef driver = new OwnerRef(OwnerType.DRIVER, UUID.fromString("01960000-0000-7000-8000-000000000101"));
		Document previous = Document.reconstitute(new DocumentRegistration(PREVIOUS_ID, driver,
				new DocumentNumber("LIC-1020304050"), "Secretaría de Movilidad de Cali",
				new ValidityPeriod(LocalDate.of(2016, 3, 1), PREVIOUS_EXPIRATION), new LicenseCategory("C1")),
				DocumentTypeCode.DRIVER_LICENSE, DocumentStatus.VALID, NOW, NOW, null, null, null);
		given(this.documents.findByIdForUpdate(PREVIOUS_ID)).willReturn(Optional.of(previous));
		given(this.documentTypes.findByCode(DocumentTypeCode.DRIVER_LICENSE)).willReturn(Optional.of(
				new DocumentTypeRules(DocumentTypeCode.DRIVER_LICENSE, OwnerType.DRIVER, true, true, true, true)));
		given(this.idGenerator.newId()).willReturn(RENEWED_ID, EVENT_ID);
		givenTheClock();
		given(this.correlationIds.currentCorrelationId()).willReturn(Optional.empty());

		// Act
		DocumentView view = this.service.renew(command("LIC-1020304099", "C2"));

		// Assert (criterio 1: license_category obligatoria en DRIVER_LICENSE)
		assertThat(view.licenseCategory()).isEqualTo("C2");
		assertThat(view.ownerType()).isEqualTo(OwnerType.DRIVER);
	}

	@Test
	void should_respond_not_found_when_the_document_does_not_exist() {
		// Arrange
		given(this.documents.findByIdForUpdate(PREVIOUS_ID)).willReturn(Optional.empty());

		// Act + Assert (criterio 2)
		assertThatExceptionOfType(ResourceNotFoundException.class)
			.isThrownBy(() -> this.service.renew(command("AT-1300-0099-2027", null)))
			.withMessage("Documento no encontrado");
		verifyNoInteractions(this.auditLog, this.outbox);
	}

	@Test
	void should_reject_a_type_missing_from_the_catalog() {
		// Arrange
		givenThePrevious(DocumentStatus.VALID);
		given(this.documentTypes.findByCode(DocumentTypeCode.SOAT)).willReturn(Optional.empty());

		// Act + Assert
		assertThatExceptionOfType(BusinessRuleViolationException.class)
			.isThrownBy(() -> this.service.renew(command("AT-1300-0099-2027", null)))
			.withMessage("El tipo de documento SOAT no existe en el catálogo");
		verify(this.documents, never()).saveRenewal(any());
	}

	@Test
	void should_check_the_number_before_the_status_of_the_previous_document() {
		// Arrange: un reintento de una renovación ya hecha encuentra el anterior en REPLACED y su número ya usado
		givenThePrevious(DocumentStatus.REPLACED);
		given(this.documentTypes.findByCode(DocumentTypeCode.SOAT)).willReturn(Optional.of(SOAT_RULES));
		given(this.documents.existsNotCancelledByTypeAndNumber(eq(DocumentTypeCode.SOAT), any())).willReturn(true);

		// Act + Assert (criterios 6 y 7)
		assertThatExceptionOfType(DomainConflictException.class)
			.isThrownBy(() -> this.service.renew(command("AT-1300-0099-2027", null)))
			.withMessage("Ya existe un documento con ese tipo y número");
		verify(this.documents, never()).saveRenewal(any());
		verifyNoInteractions(this.auditLog, this.outbox);
	}

	@Test
	void should_reject_a_previous_document_that_is_no_longer_active() {
		// Arrange
		givenThePrevious(DocumentStatus.CANCELLED);
		given(this.documentTypes.findByCode(DocumentTypeCode.SOAT)).willReturn(Optional.of(SOAT_RULES));
		given(this.idGenerator.newId()).willReturn(RENEWED_ID);
		givenTheClock();

		// Act + Assert (criterio 6)
		assertThatExceptionOfType(DomainConflictException.class)
			.isThrownBy(() -> this.service.renew(command("AT-1300-0099-2027", null)))
			.withMessage("Solo se pueden renovar documentos vigentes, por vencer o vencidos");
		verify(this.documents, never()).saveRenewal(any());
		verifyNoInteractions(this.auditLog, this.outbox);
	}

	@Test
	void should_reject_a_missing_command() {
		assertThatNullPointerException().isThrownBy(() -> this.service.renew(null)).withMessage("command");
	}

	private void givenThePrevious(DocumentStatus status) {
		Document previous = Document.reconstitute(new DocumentRegistration(PREVIOUS_ID, VEHICLE,
				new DocumentNumber("AT-1300-0045-2026"), "Seguros Demo S.A.",
				new ValidityPeriod(LocalDate.of(2026, 10, 1), PREVIOUS_EXPIRATION), null), DocumentTypeCode.SOAT,
				status, NOW, NOW, null, null, null);
		given(this.documents.findByIdForUpdate(PREVIOUS_ID)).willReturn(Optional.of(previous));
	}

	private void givenTheClock() {
		given(this.clock.today()).willReturn(TODAY);
		given(this.clock.now()).willReturn(NOW);
	}

	private static RenewDocumentCommand command(String documentNumber, String licenseCategory) {
		return new RenewDocumentCommand(PREVIOUS_ID, documentNumber, "Seguros Demo S.A.", LocalDate.of(2026, 10, 25),
				LocalDate.of(2028, 9, 24), licenseCategory);
	}

}
