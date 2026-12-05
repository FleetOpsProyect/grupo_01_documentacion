package co.edu.univalle.fleetops.document.service.infrastructure.adapter.out.persistence;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

import co.edu.univalle.fleetops.document.service.application.port.out.IdGenerator;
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
import co.edu.univalle.fleetops.document.service.infrastructure.adapter.out.persistence.entity.DocumentAuditLogJpaEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Auditoría de la renovación (HU-DOC-05, criterio 8).
 */
@ExtendWith(MockitoExtension.class)
class AuditLogPersistenceAdapterRenewalTest {

	private static final UUID PREVIOUS_ID = UUID.fromString("019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f");

	private static final UUID RENEWED_ID = UUID.fromString("019a3b10-2c4d-7e5f-8a6b-7c8d9e0f1a2b");

	private static final UUID REPLACED_AUDIT_ID = UUID.fromString("019aaa00-0000-7000-8000-0000000000b1");

	private static final UUID RENEWED_AUDIT_ID = UUID.fromString("019aaa00-0000-7000-8000-0000000000b2");

	private static final UUID CORRELATION_ID = UUID.fromString("6f1c2b7e-3d4a-4b5c-9d6e-7f8a9b0c1d2e");

	private static final OwnerRef VEHICLE = new OwnerRef(OwnerType.VEHICLE,
			UUID.fromString("01960000-0000-7000-8000-000000000001"));

	private static final Instant NOW = Instant.parse("2026-10-26T15:04:05Z");

	@Mock
	private EntityManager entityManager;

	@Mock
	private IdGenerator idGenerator;

	private AuditLogPersistenceAdapter adapter;

	@BeforeEach
	void setUp() {
		this.adapter = new AuditLogPersistenceAdapter(this.entityManager, JsonMapper.builder().build(),
				this.idGenerator);
	}

	@Test
	void should_record_replaced_on_the_previous_document_and_renewed_on_the_new_one() {
		// Arrange
		given(this.idGenerator.newId()).willReturn(REPLACED_AUDIT_ID, RENEWED_AUDIT_ID);

		// Act
		this.adapter.recordRenewal(renewal(), CORRELATION_ID);

		// Assert
		ArgumentCaptor<DocumentAuditLogJpaEntity> entries = ArgumentCaptor.forClass(DocumentAuditLogJpaEntity.class);
		verify(this.entityManager, times(2)).persist(entries.capture());
		List<DocumentAuditLogJpaEntity> values = entries.getAllValues();
		assertThat(values.get(0)).extracting(DocumentAuditLogJpaEntity::getId,
				DocumentAuditLogJpaEntity::getDocumentId, DocumentAuditLogJpaEntity::getAction,
				DocumentAuditLogJpaEntity::getCorrelationId, DocumentAuditLogJpaEntity::getCreatedAt)
			.containsExactly(REPLACED_AUDIT_ID, PREVIOUS_ID, "REPLACED", CORRELATION_ID, NOW);
		assertThat(values.get(0).getChanges()).isEqualTo("{\"before\":{\"status\":\"EXPIRED\"},"
				+ "\"after\":{\"status\":\"REPLACED\",\"replaced_by\":\"" + RENEWED_ID + "\"}}");
		assertThat(values.get(1)).extracting(DocumentAuditLogJpaEntity::getId,
				DocumentAuditLogJpaEntity::getDocumentId, DocumentAuditLogJpaEntity::getAction,
				DocumentAuditLogJpaEntity::getCorrelationId, DocumentAuditLogJpaEntity::getCreatedAt)
			.containsExactly(RENEWED_AUDIT_ID, RENEWED_ID, "RENEWED", CORRELATION_ID, NOW);
		assertThat(values.get(1).getChanges()).startsWith("{\"before\":null,\"after\":{\"document_type\":\"SOAT\"")
			.contains("\"document_number\":\"AT-1300-0099-2027\"")
			.contains("\"status\":\"VALID\"")
			.endsWith("\"previous_document_id\":\"" + PREVIOUS_ID + "\"}}");
	}

	private static DocumentRenewal renewal() {
		Document previous = Document.reconstitute(new DocumentRegistration(PREVIOUS_ID, VEHICLE,
				new DocumentNumber("AT-1300-0045-2026"), "Seguros Demo S.A.",
				new ValidityPeriod(LocalDate.of(2025, 10, 1), LocalDate.of(2026, 10, 1)), null), DocumentTypeCode.SOAT,
				DocumentStatus.EXPIRED, NOW, NOW, null, null, null);
		return previous.renew(new DocumentRegistration(RENEWED_ID, VEHICLE, new DocumentNumber("AT-1300-0099-2027"),
				"Seguros Demo S.A.", new ValidityPeriod(LocalDate.of(2026, 10, 25), LocalDate.of(2028, 9, 24)), null),
				new DocumentTypeRules(DocumentTypeCode.SOAT, OwnerType.VEHICLE, true, true, true, true),
				new DocumentStatusCalculator(30), LocalDate.of(2026, 10, 26), NOW);
	}

}
