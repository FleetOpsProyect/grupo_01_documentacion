package co.edu.univalle.fleetops.document.service.domain.model;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class DocumentCorrectionTest {

	@Test
	void should_have_no_changes_when_all_fields_are_absent() {
		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		assertThat(correction.hasChanges()).isFalse();
	}

	@Test
	void should_have_changes_when_document_number_is_present() {
		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("SOAT-12345"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		assertThat(correction.hasChanges()).isTrue();
		assertThat(correction.documentNumber().value())
				.isEqualTo("SOAT-12345");
	}

	@Test
	void should_have_changes_when_issuing_entity_is_present() {
		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.of("Seguros Colombia"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		assertThat(correction.hasChanges()).isTrue();
		assertThat(correction.issuingEntity().value())
				.isEqualTo("Seguros Colombia");
	}

	@Test
	void should_have_changes_when_issue_date_is_present() {
		LocalDate issueDate = LocalDate.of(2026, 10, 26);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(issueDate),
				CorrectionField.absent(),
				CorrectionField.absent());

		assertThat(correction.hasChanges()).isTrue();
		assertThat(correction.issueDate().value()).isEqualTo(issueDate);
	}

	@Test
	void should_have_changes_when_expiration_date_is_present() {
		LocalDate expirationDate = LocalDate.of(2027, 10, 26);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(expirationDate),
				CorrectionField.absent());

		assertThat(correction.hasChanges()).isTrue();
		assertThat(correction.expirationDate().value())
				.isEqualTo(expirationDate);
	}

	@Test
	void should_have_changes_when_license_category_is_present() {
		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of("B1"));

		assertThat(correction.hasChanges()).isTrue();
		assertThat(correction.licenseCategory().value()).isEqualTo("B1");
	}

	@Test
	void should_have_changes_when_a_field_is_explicitly_null() {
		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(null),
				CorrectionField.absent());

		assertThat(correction.hasChanges()).isTrue();
		assertThat(correction.expirationDate().present()).isTrue();
		assertThat(correction.expirationDate().value()).isNull();
	}

	@Test
	void should_have_changes_when_all_fields_are_present() {
		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("LIC-12345"),
				CorrectionField.of("Entidad de tránsito"),
				CorrectionField.of(LocalDate.of(2026, 10, 26)),
				CorrectionField.of(LocalDate.of(2027, 10, 26)),
				CorrectionField.of("B1"));

		assertThat(correction.hasChanges()).isTrue();

		assertThat(correction.documentNumber().present()).isTrue();
		assertThat(correction.issuingEntity().present()).isTrue();
		assertThat(correction.issueDate().present()).isTrue();
		assertThat(correction.expirationDate().present()).isTrue();
		assertThat(correction.licenseCategory().present()).isTrue();
	}

	@Test
	void should_reject_a_null_document_number_field() {
		assertThatNullPointerException()
				.isThrownBy(() -> new DocumentCorrection(
						null,
						CorrectionField.absent(),
						CorrectionField.absent(),
						CorrectionField.absent(),
						CorrectionField.absent()))
				.withMessage("documentNumber");
	}

	@Test
	void should_reject_a_null_issuing_entity_field() {
		assertThatNullPointerException()
				.isThrownBy(() -> new DocumentCorrection(
						CorrectionField.absent(),
						null,
						CorrectionField.absent(),
						CorrectionField.absent(),
						CorrectionField.absent()))
				.withMessage("issuingEntity");
	}

	@Test
	void should_reject_a_null_issue_date_field() {
		assertThatNullPointerException()
				.isThrownBy(() -> new DocumentCorrection(
						CorrectionField.absent(),
						CorrectionField.absent(),
						null,
						CorrectionField.absent(),
						CorrectionField.absent()))
				.withMessage("issueDate");
	}

	@Test
	void should_reject_a_null_expiration_date_field() {
		assertThatNullPointerException()
				.isThrownBy(() -> new DocumentCorrection(
						CorrectionField.absent(),
						CorrectionField.absent(),
						CorrectionField.absent(),
						null,
						CorrectionField.absent()))
				.withMessage("expirationDate");
	}

	@Test
	void should_reject_a_null_license_category_field() {
		assertThatNullPointerException()
				.isThrownBy(() -> new DocumentCorrection(
						CorrectionField.absent(),
						CorrectionField.absent(),
						CorrectionField.absent(),
						CorrectionField.absent(),
						null))
				.withMessage("licenseCategory");
	}

}
