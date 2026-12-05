package co.edu.univalle.fleetops.document.service.infrastructure.adapter.out.persistence;

import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import co.edu.univalle.fleetops.document.service.domain.exception.DomainConflictException;
import co.edu.univalle.fleetops.document.service.domain.model.Document;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentNumber;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentRegistration;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentStatus;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.LicenseCategory;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerRef;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;
import co.edu.univalle.fleetops.document.service.domain.model.ValidityPeriod;
import co.edu.univalle.fleetops.document.service.infrastructure.adapter.out.persistence.entity.DocumentJpaEntity;
import co.edu.univalle.fleetops.document.service.infrastructure.adapter.out.persistence.repository.DocumentJpaRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
class DocumentPersistenceAdapterCorrectionTest {

	private static final UUID DOCUMENT_ID =
			UUID.fromString("019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f");

	private static final UUID OWNER_ID =
			UUID.fromString("01960000-0000-7000-8000-000000000001");

	private static final UUID PREVIOUS_DOCUMENT_ID =
			UUID.fromString("01960000-0000-7000-8000-000000000002");

	private static final Instant CREATED =
			Instant.parse("2026-10-01T15:04:05Z");

	private static final Instant NOW =
			Instant.parse("2026-10-26T15:04:05Z");

	private static final LocalDate ISSUE_DATE =
			LocalDate.of(2026, 10, 1);

	private static final LocalDate EXPIRATION_DATE =
			LocalDate.of(2027, 10, 1);

	@Mock
	private DocumentJpaRepository repository;

	@InjectMocks
	private DocumentPersistenceAdapter adapter;

	private static DocumentJpaEntity entity(DocumentTypeCode type,
											OwnerType ownerType, LocalDate expirationDate,
											String licenseCategory) {

		DocumentJpaEntity entity = new DocumentJpaEntity(
				DOCUMENT_ID,
				type.name(),
				ownerType.name(),
				OWNER_ID,
				"DOC-12345",
				"Entidad Original",
				ISSUE_DATE,
				expirationDate,
				"VALID",
				licenseCategory,
				CREATED,
				CREATED);

		ReflectionTestUtils.setField(entity, "previousDocumentId",
				PREVIOUS_DOCUMENT_ID);
		ReflectionTestUtils.setField(entity, "version", 3);

		return entity;
	}

	private static Document correctedDocument(DocumentTypeCode type,
											  OwnerType ownerType, LocalDate expirationDate,
											  LicenseCategory licenseCategory, DocumentStatus status) {

		DocumentRegistration registration = new DocumentRegistration(
				DOCUMENT_ID,
				new OwnerRef(ownerType, OWNER_ID),
				new DocumentNumber("DOC-98765"),
				"Entidad Corregida",
				new ValidityPeriod(ISSUE_DATE.plusDays(5), expirationDate),
				licenseCategory);

		return Document.reconstitute(
				registration,
				type,
				status,
				CREATED,
				NOW,
				PREVIOUS_DOCUMENT_ID,
				null,
				null);
	}

	private static DataIntegrityViolationException violation(String constraint) {
		return new DataIntegrityViolationException("violación",
				new ConstraintViolationException(
						"violación", new SQLException("23505"), constraint));
	}

	@Test
	void should_update_the_existing_document_with_corrected_values() {
		// Arrange
		DocumentJpaEntity entity = entity(
				DocumentTypeCode.SOAT, OwnerType.VEHICLE,
				EXPIRATION_DATE, null);

		LocalDate correctedExpiration = EXPIRATION_DATE.plusDays(30);

		Document corrected = correctedDocument(
				DocumentTypeCode.SOAT, OwnerType.VEHICLE,
				correctedExpiration, null, DocumentStatus.VALID);

		given(this.repository.findById(DOCUMENT_ID))
				.willReturn(Optional.of(entity));

		// Act
		this.adapter.updateCorrection(corrected);

		// Assert
		assertThat(entity.getDocumentNumber()).isEqualTo("DOC-98765");
		assertThat(entity.getIssuingEntity()).isEqualTo("Entidad Corregida");
		assertThat(entity.getIssueDate()).isEqualTo(ISSUE_DATE.plusDays(5));
		assertThat(entity.getExpirationDate()).isEqualTo(correctedExpiration);
		assertThat(entity.getLicenseCategory()).isNull();
		assertThat(entity.getStatus()).isEqualTo("VALID");
		assertThat(entity.getUpdatedAt()).isEqualTo(NOW);

		verify(this.repository).findById(DOCUMENT_ID);
		verify(this.repository).flush();
		verifyNoMoreInteractions(this.repository);
	}

	@Test
	void should_update_the_driver_license_category() {
		// Arrange
		DocumentJpaEntity entity = entity(
				DocumentTypeCode.DRIVER_LICENSE, OwnerType.DRIVER,
				EXPIRATION_DATE, "C1");

		Document corrected = correctedDocument(
				DocumentTypeCode.DRIVER_LICENSE, OwnerType.DRIVER,
				EXPIRATION_DATE, new LicenseCategory("B2"),
				DocumentStatus.VALID);

		given(this.repository.findById(DOCUMENT_ID))
				.willReturn(Optional.of(entity));

		// Act
		this.adapter.updateCorrection(corrected);

		// Assert
		assertThat(entity.getLicenseCategory()).isEqualTo("B2");
		assertThat(entity.getDocumentType()).isEqualTo("DRIVER_LICENSE");
		assertThat(entity.getOwnerType()).isEqualTo("DRIVER");
		assertThat(entity.getExpirationDate()).isEqualTo(EXPIRATION_DATE);

		verify(this.repository).findById(DOCUMENT_ID);
		verify(this.repository).flush();
		verifyNoMoreInteractions(this.repository);
	}

	@Test
	void should_update_a_property_card_without_expiration_date() {
		// Arrange
		DocumentJpaEntity entity = entity(
				DocumentTypeCode.PROPERTY_CARD, OwnerType.VEHICLE,
				null, null);

		Document corrected = correctedDocument(
				DocumentTypeCode.PROPERTY_CARD, OwnerType.VEHICLE,
				null, null, DocumentStatus.VALID);

		given(this.repository.findById(DOCUMENT_ID))
				.willReturn(Optional.of(entity));

		// Act
		this.adapter.updateCorrection(corrected);

		// Assert
		assertThat(entity.getDocumentNumber()).isEqualTo("DOC-98765");
		assertThat(entity.getIssuingEntity()).isEqualTo("Entidad Corregida");
		assertThat(entity.getExpirationDate()).isNull();
		assertThat(entity.getLicenseCategory()).isNull();
		assertThat(entity.getStatus()).isEqualTo("VALID");

		verify(this.repository).findById(DOCUMENT_ID);
		verify(this.repository).flush();
		verifyNoMoreInteractions(this.repository);
	}

	@Test
	void should_preserve_identity_and_historical_information() {
		// Arrange
		DocumentJpaEntity entity = entity(
				DocumentTypeCode.SOAT, OwnerType.VEHICLE,
				EXPIRATION_DATE, null);

		Document corrected = correctedDocument(
				DocumentTypeCode.SOAT, OwnerType.VEHICLE,
				EXPIRATION_DATE, null, DocumentStatus.VALID);

		given(this.repository.findById(DOCUMENT_ID))
				.willReturn(Optional.of(entity));

		// Act
		this.adapter.updateCorrection(corrected);

		// Assert
		assertThat(entity.getDocumentId()).isEqualTo(DOCUMENT_ID);
		assertThat(entity.getDocumentType()).isEqualTo("SOAT");
		assertThat(entity.getOwnerType()).isEqualTo("VEHICLE");
		assertThat(entity.getOwnerId()).isEqualTo(OWNER_ID);

		assertThat(entity.getPreviousDocumentId())
				.isEqualTo(PREVIOUS_DOCUMENT_ID);

		assertThat(entity.getCreatedAt()).isEqualTo(CREATED);
		assertThat(entity.getUpdatedAt()).isEqualTo(NOW);

		assertThat(entity.getCancellationReason()).isNull();
		assertThat(entity.getCancelledAt()).isNull();

		assertThat(entity.getVersion()).isEqualTo(3);

		verify(this.repository).findById(DOCUMENT_ID);
		verify(this.repository).flush();
		verifyNoMoreInteractions(this.repository);
	}

	@Test
	void should_update_the_document_status_when_validity_changes() {
		// Arrange
		DocumentJpaEntity entity = entity(
				DocumentTypeCode.SOAT, OwnerType.VEHICLE,
				EXPIRATION_DATE, null);

		LocalDate correctedExpiration = LocalDate.of(2026, 10, 20);

		Document corrected = correctedDocument(
				DocumentTypeCode.SOAT, OwnerType.VEHICLE,
				correctedExpiration, null, DocumentStatus.EXPIRED);

		given(this.repository.findById(DOCUMENT_ID))
				.willReturn(Optional.of(entity));

		// Act
		this.adapter.updateCorrection(corrected);

		// Assert
		assertThat(entity.getStatus()).isEqualTo("EXPIRED");
		assertThat(entity.getExpirationDate()).isEqualTo(correctedExpiration);
		assertThat(entity.getUpdatedAt()).isEqualTo(NOW);

		verify(this.repository).findById(DOCUMENT_ID);
		verify(this.repository).flush();
		verifyNoMoreInteractions(this.repository);
	}

	@Test
	void should_fail_to_update_correction_of_a_missing_document() {
		// Arrange
		Document corrected = correctedDocument(
				DocumentTypeCode.SOAT, OwnerType.VEHICLE,
				EXPIRATION_DATE, null, DocumentStatus.VALID);

		given(this.repository.findById(DOCUMENT_ID))
				.willReturn(Optional.empty());

		// Act and Assert
		assertThatIllegalStateException()
				.isThrownBy(() -> this.adapter.updateCorrection(corrected))
				.withMessageContaining(DOCUMENT_ID.toString());

		verify(this.repository).findById(DOCUMENT_ID);
		verifyNoMoreInteractions(this.repository);
	}

	@Test
	void should_translate_duplicate_document_number_during_correction() {
		// Arrange
		DocumentJpaEntity entity = entity(
				DocumentTypeCode.SOAT, OwnerType.VEHICLE,
				EXPIRATION_DATE, null);

		Document corrected = correctedDocument(
				DocumentTypeCode.SOAT, OwnerType.VEHICLE,
				EXPIRATION_DATE, null, DocumentStatus.VALID);

		given(this.repository.findById(DOCUMENT_ID))
				.willReturn(Optional.of(entity));

		doThrow(violation("uk_documents_type_number"))
				.when(this.repository).flush();

		// Act and Assert
		assertThatExceptionOfType(DomainConflictException.class)
				.isThrownBy(() -> this.adapter.updateCorrection(corrected))
				.withMessage("Ya existe un documento con ese tipo y número");

		verify(this.repository).findById(DOCUMENT_ID);
		verify(this.repository).flush();
		verifyNoMoreInteractions(this.repository);
	}

	@Test
	void should_rethrow_other_integrity_violations_during_correction() {
		// Arrange
		DocumentJpaEntity entity = entity(
				DocumentTypeCode.SOAT, OwnerType.VEHICLE,
				EXPIRATION_DATE, null);

		Document corrected = correctedDocument(
				DocumentTypeCode.SOAT, OwnerType.VEHICLE,
				EXPIRATION_DATE, null, DocumentStatus.VALID);

		DataIntegrityViolationException other =
				violation("ck_documents_license_category");

		given(this.repository.findById(DOCUMENT_ID))
				.willReturn(Optional.of(entity));

		doThrow(other).when(this.repository).flush();

		// Act and Assert
		assertThatExceptionOfType(DataIntegrityViolationException.class)
				.isThrownBy(() -> this.adapter.updateCorrection(corrected))
				.isSameAs(other);

		verify(this.repository).findById(DOCUMENT_ID);
		verify(this.repository).flush();
		verifyNoMoreInteractions(this.repository);
	}

	@Test
	void should_rethrow_integrity_violation_without_constraint_name() {
		// Arrange
		DocumentJpaEntity entity = entity(
				DocumentTypeCode.SOAT, OwnerType.VEHICLE,
				EXPIRATION_DATE, null);

		Document corrected = correctedDocument(
				DocumentTypeCode.SOAT, OwnerType.VEHICLE,
				EXPIRATION_DATE, null, DocumentStatus.VALID);

		DataIntegrityViolationException other =
				new DataIntegrityViolationException("sin causa");

		given(this.repository.findById(DOCUMENT_ID))
				.willReturn(Optional.of(entity));

		doThrow(other).when(this.repository).flush();

		// Act and Assert
		assertThatExceptionOfType(DataIntegrityViolationException.class)
				.isThrownBy(() -> this.adapter.updateCorrection(corrected))
				.isSameAs(other);

		verify(this.repository).findById(DOCUMENT_ID);
		verify(this.repository).flush();
		verifyNoMoreInteractions(this.repository);
	}

}
