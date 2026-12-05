package co.edu.univalle.fleetops.document.service.infrastructure.adapter.out.persistence;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import co.edu.univalle.fleetops.document.service.application.port.out.IdGenerator;
import co.edu.univalle.fleetops.document.service.domain.model.Document;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentNumber;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentRegistration;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentStatus;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.LicenseCategory;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerRef;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;
import co.edu.univalle.fleetops.document.service.domain.model.ValidityPeriod;
import co.edu.univalle.fleetops.document.service.infrastructure.adapter.out.persistence.entity.DocumentAuditLogJpaEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
class AuditLogPersistenceAdapterCorrectionTest {

	private static final UUID AUDIT_ID = UUID.randomUUID();

	private static final UUID DOCUMENT_ID = UUID.randomUUID();

	private static final UUID OWNER_ID = UUID.randomUUID();

	private static final UUID CORRELATION_ID = UUID.randomUUID();

	private static final Instant CREATED =
			Instant.parse("2026-10-01T15:00:00Z");

	private static final Instant NOW =
			Instant.parse("2026-10-26T15:00:00Z");

	private static final LocalDate ISSUE_DATE =
			LocalDate.of(2025, 10, 20);

	private static final LocalDate PREVIOUS_EXPIRATION =
			LocalDate.of(2026, 10, 20);

	private static final LocalDate NEW_EXPIRATION =
			LocalDate.of(2027, 10, 20);

	@Mock
	private EntityManager entityManager;

	@Mock
	private IdGenerator idGenerator;

	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	private AuditLogPersistenceAdapter adapter;

	@BeforeEach
	void setUp() {
		this.adapter = new AuditLogPersistenceAdapter(
				this.entityManager, this.jsonMapper, this.idGenerator);
	}

	private static Document document(DocumentTypeCode type,
									 OwnerType ownerType, String number, String issuingEntity,
									 ValidityPeriod validity, LicenseCategory category,
									 DocumentStatus status, Instant updatedAt) {

		DocumentRegistration registration = new DocumentRegistration(
				DOCUMENT_ID,
				new OwnerRef(ownerType, OWNER_ID),
				new DocumentNumber(number),
				issuingEntity,
				validity,
				category);

		return Document.reconstitute(
				registration,
				type,
				status,
				CREATED,
				updatedAt,
				null,
				null,
				null);
	}

	private DocumentAuditLogJpaEntity captureAuditEntry() {
		ArgumentCaptor<DocumentAuditLogJpaEntity> captor =
				ArgumentCaptor.forClass(DocumentAuditLogJpaEntity.class);

		verify(this.entityManager).persist(captor.capture());

		return captor.getValue();
	}

	@Test
	void should_record_correction_with_before_and_after_snapshots() {
		// Arrange
		Document previous = document(
				DocumentTypeCode.SOAT,
				OwnerType.VEHICLE,
				"SOAT-12345",
				"Entidad Original",
				new ValidityPeriod(ISSUE_DATE, PREVIOUS_EXPIRATION),
				null,
				DocumentStatus.EXPIRED,
				CREATED);

		Document corrected = document(
				DocumentTypeCode.SOAT,
				OwnerType.VEHICLE,
				"SOAT-98765",
				"Entidad Corregida",
				new ValidityPeriod(ISSUE_DATE.plusDays(5), NEW_EXPIRATION),
				null,
				DocumentStatus.VALID,
				NOW);

		given(this.idGenerator.newId()).willReturn(AUDIT_ID);

		// Act
		this.adapter.recordCorrection(previous, corrected, CORRELATION_ID);

		// Assert
		DocumentAuditLogJpaEntity entry = captureAuditEntry();

		assertThat(entry.getId()).isEqualTo(AUDIT_ID);
		assertThat(entry.getDocumentId()).isEqualTo(DOCUMENT_ID);
		assertThat(entry.getAction()).isEqualTo("CORRECTED");
		assertThat(entry.getReason()).isNull();
		assertThat(entry.getCorrelationId()).isEqualTo(CORRELATION_ID);
		assertThat(entry.getCreatedAt()).isEqualTo(NOW);

		JsonNode changes = this.jsonMapper.readTree(entry.getChanges());

		assertThat(changes.size()).isEqualTo(2);

		JsonNode before = changes.get("before");
		JsonNode after = changes.get("after");

		assertThat(before.size()).isEqualTo(10);
		assertThat(after.size()).isEqualTo(10);

		assertThat(before.get("document_number").asString())
				.isEqualTo("SOAT-12345");
		assertThat(after.get("document_number").asString())
				.isEqualTo("SOAT-98765");

		assertThat(before.get("issuing_entity").asString())
				.isEqualTo("Entidad Original");
		assertThat(after.get("issuing_entity").asString())
				.isEqualTo("Entidad Corregida");

		assertThat(before.get("issue_date").asString())
				.isEqualTo(ISSUE_DATE.toString());
		assertThat(after.get("issue_date").asString())
				.isEqualTo(ISSUE_DATE.plusDays(5).toString());

		assertThat(before.get("expiration_date").asString())
				.isEqualTo(PREVIOUS_EXPIRATION.toString());
		assertThat(after.get("expiration_date").asString())
				.isEqualTo(NEW_EXPIRATION.toString());

		assertThat(before.get("status").asString()).isEqualTo("EXPIRED");
		assertThat(after.get("status").asString()).isEqualTo("VALID");

		assertThat(before.get("updated_at").asString())
				.isEqualTo(CREATED.toString());
		assertThat(after.get("updated_at").asString())
				.isEqualTo(NOW.toString());

		assertUnchangedFields(before, after);

		verify(this.idGenerator).newId();
		verifyNoMoreInteractions(this.entityManager, this.idGenerator);
	}

	private static void assertUnchangedFields(JsonNode before, JsonNode after) {
		assertThat(before.get("document_type").asString())
				.isEqualTo("SOAT");

		assertThat(before.get("owner_type").asString())
				.isEqualTo("VEHICLE");

		assertThat(before.get("owner_id").asString())
				.isEqualTo(OWNER_ID.toString());

		assertThat(before.get("license_category").isNull()).isTrue();

		assertThat(after.get("document_type"))
				.isEqualTo(before.get("document_type"));

		assertThat(after.get("owner_type"))
				.isEqualTo(before.get("owner_type"));

		assertThat(after.get("owner_id"))
				.isEqualTo(before.get("owner_id"));

		assertThat(after.get("license_category"))
				.isEqualTo(before.get("license_category"));
	}

	@Test
	void should_record_driver_license_category_correction() {
		// Arrange
		Document previous = document(
				DocumentTypeCode.DRIVER_LICENSE,
				OwnerType.DRIVER,
				"LIC-12345",
				"Entidad Original",
				new ValidityPeriod(ISSUE_DATE, NEW_EXPIRATION),
				new LicenseCategory("C1"),
				DocumentStatus.VALID,
				CREATED);

		Document corrected = document(
				DocumentTypeCode.DRIVER_LICENSE,
				OwnerType.DRIVER,
				"LIC-12345",
				"Entidad Original",
				new ValidityPeriod(ISSUE_DATE, NEW_EXPIRATION),
				new LicenseCategory("B2"),
				DocumentStatus.VALID,
				NOW);

		given(this.idGenerator.newId()).willReturn(AUDIT_ID);

		// Act
		this.adapter.recordCorrection(previous, corrected, CORRELATION_ID);

		// Assert
		DocumentAuditLogJpaEntity entry = captureAuditEntry();

		JsonNode changes = this.jsonMapper.readTree(entry.getChanges());

		JsonNode before = changes.get("before");
		JsonNode after = changes.get("after");

		assertThat(entry.getAction()).isEqualTo("CORRECTED");

		assertThat(before.get("license_category").asString())
				.isEqualTo("C1");

		assertThat(after.get("license_category").asString())
				.isEqualTo("B2");

		assertThat(after.get("document_type").asString())
				.isEqualTo("DRIVER_LICENSE");

		assertThat(after.get("owner_type").asString())
				.isEqualTo("DRIVER");

		assertThat(after.get("expiration_date"))
				.isEqualTo(before.get("expiration_date"));

		assertThat(after.get("status"))
				.isEqualTo(before.get("status"));

		verify(this.idGenerator).newId();
		verifyNoMoreInteractions(this.entityManager, this.idGenerator);
	}

	@Test
	void should_record_property_card_correction_without_expiration_or_correlation() {
		// Arrange
		Document previous = document(
				DocumentTypeCode.PROPERTY_CARD,
				OwnerType.VEHICLE,
				"PROP-12345",
				"Entidad Original",
				new ValidityPeriod(ISSUE_DATE, null),
				null,
				DocumentStatus.VALID,
				CREATED);

		Document corrected = document(
				DocumentTypeCode.PROPERTY_CARD,
				OwnerType.VEHICLE,
				"PROP-12345",
				"Entidad Corregida",
				new ValidityPeriod(ISSUE_DATE, null),
				null,
				DocumentStatus.VALID,
				NOW);

		given(this.idGenerator.newId()).willReturn(AUDIT_ID);

		// Act
		this.adapter.recordCorrection(previous, corrected, null);

		// Assert
		DocumentAuditLogJpaEntity entry = captureAuditEntry();

		assertThat(entry.getAction()).isEqualTo("CORRECTED");
		assertThat(entry.getCorrelationId()).isNull();
		assertThat(entry.getReason()).isNull();

		JsonNode changes = this.jsonMapper.readTree(entry.getChanges());

		JsonNode before = changes.get("before");
		JsonNode after = changes.get("after");

		assertThat(before.get("expiration_date").isNull()).isTrue();
		assertThat(after.get("expiration_date").isNull()).isTrue();

		assertThat(before.get("license_category").isNull()).isTrue();
		assertThat(after.get("license_category").isNull()).isTrue();

		assertThat(before.get("issuing_entity").asString())
				.isEqualTo("Entidad Original");

		assertThat(after.get("issuing_entity").asString())
				.isEqualTo("Entidad Corregida");

		verify(this.idGenerator).newId();
		verifyNoMoreInteractions(this.entityManager, this.idGenerator);
	}

	@Test
	void should_propagate_persistence_failure_when_recording_correction() {
		// Arrange
		Document previous = document(
				DocumentTypeCode.SOAT,
				OwnerType.VEHICLE,
				"SOAT-12345",
				"Entidad Original",
				new ValidityPeriod(ISSUE_DATE, PREVIOUS_EXPIRATION),
				null,
				DocumentStatus.EXPIRED,
				CREATED);

		Document corrected = document(
				DocumentTypeCode.SOAT,
				OwnerType.VEHICLE,
				"SOAT-12345",
				"Entidad Original",
				new ValidityPeriod(ISSUE_DATE, NEW_EXPIRATION),
				null,
				DocumentStatus.VALID,
				NOW);

		given(this.idGenerator.newId()).willReturn(AUDIT_ID);

		PersistenceException failure =
				new PersistenceException("No fue posible registrar la auditoría");

		doThrow(failure).when(this.entityManager)
				.persist(any(DocumentAuditLogJpaEntity.class));

		// Act and Assert
		assertThatExceptionOfType(PersistenceException.class)
				.isThrownBy(() -> this.adapter.recordCorrection(
						previous, corrected, CORRELATION_ID))
				.isSameAs(failure);

		verify(this.idGenerator).newId();

		verify(this.entityManager)
				.persist(any(DocumentAuditLogJpaEntity.class));

		verifyNoMoreInteractions(this.entityManager, this.idGenerator);
	}

}
