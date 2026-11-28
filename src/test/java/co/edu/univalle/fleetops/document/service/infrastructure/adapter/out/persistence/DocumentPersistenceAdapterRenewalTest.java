package co.edu.univalle.fleetops.document.service.infrastructure.adapter.out.persistence;

import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import co.edu.univalle.fleetops.document.service.domain.exception.DomainConflictException;
import co.edu.univalle.fleetops.document.service.domain.model.Document;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentNumber;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentRegistration;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentRenewal;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentStatus;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeRules;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerRef;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;
import co.edu.univalle.fleetops.document.service.domain.model.ValidityPeriod;
import co.edu.univalle.fleetops.document.service.domain.service.DocumentStatusCalculator;
import co.edu.univalle.fleetops.document.service.infrastructure.adapter.out.persistence.entity.DocumentJpaEntity;
import co.edu.univalle.fleetops.document.service.infrastructure.adapter.out.persistence.repository.DocumentJpaRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;

/**
 * Persistencia de la renovación (HU-DOC-05).
 */
@ExtendWith(MockitoExtension.class)
class DocumentPersistenceAdapterRenewalTest {

	private static final UUID PREVIOUS_ID = UUID.fromString("019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f");

	private static final UUID RENEWED_ID = UUID.fromString("019a3b10-2c4d-7e5f-8a6b-7c8d9e0f1a2b");

	private static final OwnerRef VEHICLE = new OwnerRef(OwnerType.VEHICLE,
			UUID.fromString("01960000-0000-7000-8000-000000000001"));

	private static final Instant CREATED_AT = Instant.parse("2025-10-01T15:00:00Z");

	private static final Instant NOW = Instant.parse("2026-10-26T15:04:05Z");

	@Mock
	private DocumentJpaRepository repository;

	@InjectMocks
	private DocumentPersistenceAdapter adapter;

	@Test
	void should_read_the_previous_document_locking_its_row() {
		// Arrange
		given(this.repository.findForUpdate(PREVIOUS_ID)).willReturn(Optional.of(previousEntity()));

		// Act
		Optional<Document> found = this.adapter.findByIdForUpdate(PREVIOUS_ID);

		// Assert
		assertThat(found).get()
			.extracting(Document::id, Document::status)
			.containsExactly(PREVIOUS_ID, DocumentStatus.VALID);
	}

	@Test
	void should_replace_the_previous_document_before_inserting_the_new_one() {
		// Arrange
		DocumentJpaEntity previous = previousEntity();
		given(this.repository.findById(PREVIOUS_ID)).willReturn(Optional.of(previous));

		// Act
		this.adapter.saveRenewal(renewal());

		// Assert (ADR-DOC-11: el trigger exige el anterior en REPLACED antes del INSERT)
		InOrder order = inOrder(this.repository);
		order.verify(this.repository).findById(PREVIOUS_ID);
		order.verify(this.repository).flush();
		ArgumentCaptor<DocumentJpaEntity> inserted = ArgumentCaptor.forClass(DocumentJpaEntity.class);
		order.verify(this.repository).saveAndFlush(inserted.capture());
		assertThat(previous.getStatus()).isEqualTo("REPLACED");
		assertThat(previous.getUpdatedAt()).isEqualTo(NOW);
		assertThat(inserted.getValue().getDocumentId()).isEqualTo(RENEWED_ID);
		assertThat(inserted.getValue().getPreviousDocumentId()).isEqualTo(PREVIOUS_ID);
		assertThat(inserted.getValue().getStatus()).isEqualTo("VALID");
		assertThat(inserted.getValue().getVersion()).isNull();
	}

	@Test
	void should_translate_the_type_number_unique_constraint_to_the_renewal_conflict() {
		// Arrange
		given(this.repository.findById(PREVIOUS_ID)).willReturn(Optional.of(previousEntity()));
		given(this.repository.saveAndFlush(any())).willThrow(violation("uk_documents_type_number"));

		// Act + Assert (criterio 7)
		assertThatExceptionOfType(DomainConflictException.class).isThrownBy(() -> this.adapter.saveRenewal(renewal()))
			.withMessage("Ya existe un documento con ese tipo y número");
	}

	@Test
	void should_translate_the_previous_document_unique_constraint_to_the_status_conflict() {
		// Arrange
		given(this.repository.findById(PREVIOUS_ID)).willReturn(Optional.of(previousEntity()));
		given(this.repository.saveAndFlush(any())).willThrow(violation("uk_documents_previous_document"));

		// Act + Assert (criterio 7: el documento anterior ya tiene una renovación)
		assertThatExceptionOfType(DomainConflictException.class).isThrownBy(() -> this.adapter.saveRenewal(renewal()))
			.withMessage("Solo se pueden renovar documentos vigentes, por vencer o vencidos");
	}

	@Test
	void should_rethrow_any_other_integrity_violation() {
		// Arrange
		DataIntegrityViolationException other = violation("ck_documents_renewal_expiration_later");
		given(this.repository.findById(PREVIOUS_ID)).willReturn(Optional.of(previousEntity()));
		given(this.repository.saveAndFlush(any())).willThrow(other);

		// Act + Assert
		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> this.adapter.saveRenewal(renewal()))
			.isSameAs(other);
	}

	private static DataIntegrityViolationException violation(String constraint) {
		return new DataIntegrityViolationException("violación",
				new ConstraintViolationException("violación", new SQLException("23505"), constraint));
	}

	private static DocumentJpaEntity previousEntity() {
		return new DocumentJpaEntity(PREVIOUS_ID, "SOAT", "VEHICLE", VEHICLE.ownerId(), "AT-1300-0045-2026",
				"Seguros Demo S.A.", LocalDate.of(2026, 10, 1), LocalDate.of(2027, 9, 30), "VALID", null, CREATED_AT,
				CREATED_AT);
	}

	private static DocumentRenewal renewal() {
		Document previous = DocumentPersistenceMapper.toDomain(previousEntity());
		return previous.renew(new DocumentRegistration(RENEWED_ID, VEHICLE, new DocumentNumber("AT-1300-0099-2027"),
				"Seguros Demo S.A.", new ValidityPeriod(LocalDate.of(2026, 10, 25), LocalDate.of(2028, 9, 24)), null),
				new DocumentTypeRules(DocumentTypeCode.SOAT, OwnerType.VEHICLE, true, true, true, true),
				new DocumentStatusCalculator(30), LocalDate.of(2026, 10, 26), NOW);
	}

}
