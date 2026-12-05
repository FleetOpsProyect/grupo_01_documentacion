package co.edu.univalle.fleetops.document.service.domain.event;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerRef;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class DocumentRenewedTest {

	private static final UUID DOCUMENT_ID =
			UUID.fromString("019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f");

	private static final UUID PREVIOUS_DOCUMENT_ID =
			UUID.fromString("01960000-0000-7000-8000-000000000002");

	private static final OwnerRef VEHICLE = new OwnerRef(OwnerType.VEHICLE,
			UUID.fromString("01960000-0000-7000-8000-000000000001"));

	private static final LocalDate PREVIOUS_EXPIRATION =
			LocalDate.of(2026, 10, 20);

	private static final LocalDate NEW_EXPIRATION =
			LocalDate.of(2027, 10, 20);

	private static final Instant NOW =
			Instant.parse("2026-10-26T15:04:05Z");

	@Test
	void should_create_a_document_renewed_event_from_correction() {
		DocumentRenewed event = new DocumentRenewed(
				DOCUMENT_ID, DOCUMENT_ID, RenewalOrigin.CORRECTION,
				DocumentTypeCode.SOAT, VEHICLE,
				PREVIOUS_EXPIRATION, NEW_EXPIRATION, NOW);

		assertThat(event.documentId()).isEqualTo(DOCUMENT_ID);
		assertThat(event.previousDocumentId()).isEqualTo(DOCUMENT_ID);
		assertThat(event.origin()).isEqualTo(RenewalOrigin.CORRECTION);
		assertThat(event.documentType()).isEqualTo(DocumentTypeCode.SOAT);
		assertThat(event.owner()).isEqualTo(VEHICLE);
		assertThat(event.previousExpirationDate()).isEqualTo(PREVIOUS_EXPIRATION);
		assertThat(event.newExpirationDate()).isEqualTo(NEW_EXPIRATION);
		assertThat(event.occurredAt()).isEqualTo(NOW);
	}

	@Test
	void should_create_a_document_renewed_event_from_renewal() {
		DocumentRenewed event = new DocumentRenewed(
				DOCUMENT_ID, PREVIOUS_DOCUMENT_ID, RenewalOrigin.RENEWAL,
				DocumentTypeCode.SOAT, VEHICLE,
				PREVIOUS_EXPIRATION, NEW_EXPIRATION, NOW);

		assertThat(event.origin()).isEqualTo(RenewalOrigin.RENEWAL);
		assertThat(event.documentId()).isEqualTo(DOCUMENT_ID);
		assertThat(event.previousDocumentId()).isEqualTo(PREVIOUS_DOCUMENT_ID);
		assertThat(event.documentId()).isNotEqualTo(event.previousDocumentId());
	}

	@Test
	void should_reject_null_document_id() {
		assertThatNullPointerException()
				.isThrownBy(() -> new DocumentRenewed(
						null, DOCUMENT_ID, RenewalOrigin.CORRECTION,
						DocumentTypeCode.SOAT, VEHICLE,
						PREVIOUS_EXPIRATION, NEW_EXPIRATION, NOW))
				.withMessage("documentId");
	}

	@Test
	void should_reject_null_previous_document_id() {
		assertThatNullPointerException()
				.isThrownBy(() -> new DocumentRenewed(
						DOCUMENT_ID, null, RenewalOrigin.CORRECTION,
						DocumentTypeCode.SOAT, VEHICLE,
						PREVIOUS_EXPIRATION, NEW_EXPIRATION, NOW))
				.withMessage("previousDocumentId");
	}

	@Test
	void should_reject_null_origin() {
		assertThatNullPointerException()
				.isThrownBy(() -> new DocumentRenewed(
						DOCUMENT_ID, DOCUMENT_ID, null,
						DocumentTypeCode.SOAT, VEHICLE,
						PREVIOUS_EXPIRATION, NEW_EXPIRATION, NOW))
				.withMessage("origin");
	}

	@Test
	void should_reject_null_document_type() {
		assertThatNullPointerException()
				.isThrownBy(() -> new DocumentRenewed(
						DOCUMENT_ID, DOCUMENT_ID, RenewalOrigin.CORRECTION,
						null, VEHICLE,
						PREVIOUS_EXPIRATION, NEW_EXPIRATION, NOW))
				.withMessage("documentType");
	}

	@Test
	void should_reject_null_owner() {
		assertThatNullPointerException()
				.isThrownBy(() -> new DocumentRenewed(
						DOCUMENT_ID, DOCUMENT_ID, RenewalOrigin.CORRECTION,
						DocumentTypeCode.SOAT, null,
						PREVIOUS_EXPIRATION, NEW_EXPIRATION, NOW))
				.withMessage("owner");
	}

	@Test
	void should_reject_null_previous_expiration_date() {
		assertThatNullPointerException()
				.isThrownBy(() -> new DocumentRenewed(
						DOCUMENT_ID, DOCUMENT_ID, RenewalOrigin.CORRECTION,
						DocumentTypeCode.SOAT, VEHICLE,
						null, NEW_EXPIRATION, NOW))
				.withMessage("previousExpirationDate");
	}

	@Test
	void should_reject_null_new_expiration_date() {
		assertThatNullPointerException()
				.isThrownBy(() -> new DocumentRenewed(
						DOCUMENT_ID, DOCUMENT_ID, RenewalOrigin.CORRECTION,
						DocumentTypeCode.SOAT, VEHICLE,
						PREVIOUS_EXPIRATION, null, NOW))
				.withMessage("newExpirationDate");
	}

	@Test
	void should_reject_null_occurred_at() {
		assertThatNullPointerException()
				.isThrownBy(() -> new DocumentRenewed(
						DOCUMENT_ID, DOCUMENT_ID, RenewalOrigin.CORRECTION,
						DocumentTypeCode.SOAT, VEHICLE,
						PREVIOUS_EXPIRATION, NEW_EXPIRATION, null))
				.withMessage("occurredAt");
	}

}
