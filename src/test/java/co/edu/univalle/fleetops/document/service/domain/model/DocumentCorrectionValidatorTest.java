package co.edu.univalle.fleetops.document.service.domain.model;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import co.edu.univalle.fleetops.document.service.domain.exception.BusinessRuleViolationException;
import co.edu.univalle.fleetops.document.service.domain.exception.InvalidCorrectionFieldException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class DocumentCorrectionValidatorTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 10, 26);

	@ParameterizedTest
	@ValueSource(strings = {
			"SOAT-12345",
			"12345",
			"abc-123",
			"123456789012345678901234567890"
	})
	void should_accept_a_valid_document_number(String value) {
		DocumentNumber result =
				DocumentCorrectionValidator.validateDocumentNumber(value);

		assertThat(result.value()).isEqualTo(value);
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {
			"1234",
			"1234567890123456789012345678901",
			"SOAT_12345",
			"SOAT 12345",
			"SOAT@12345"
	})
	void should_reject_an_invalid_document_number(String value) {
		assertThatExceptionOfType(InvalidCorrectionFieldException.class)
				.isThrownBy(() -> DocumentCorrectionValidator.validateDocumentNumber(value))
				.withMessage("Los datos del documento no son válidos")
				.satisfies(exception -> {
					assertThat(exception.field()).isEqualTo("document_number");
					assertThat(exception.fieldMessage())
							.isEqualTo("Debe contener entre 5 y 30 caracteres alfanuméricos o guiones");
				});
	}

	@ParameterizedTest
	@ValueSource(strings = {"ABC", "Seguros Colombia"})
	void should_accept_a_valid_issuing_entity(String value) {
		String result =
				DocumentCorrectionValidator.validateIssuingEntity(value);

		assertThat(result).isEqualTo(value);
	}

	@Test
	void should_accept_an_issuing_entity_with_exactly_100_characters() {
		String value = "A".repeat(100);

		String result =
				DocumentCorrectionValidator.validateIssuingEntity(value);

		assertThat(result).isEqualTo(value);
	}

	@Test
	void should_normalize_the_issuing_entity() {
		String result =
				DocumentCorrectionValidator.validateIssuingEntity("  Seguros Colombia  ");

		assertThat(result).isEqualTo("Seguros Colombia");
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"A", "AB", "   "})
	void should_reject_an_issuing_entity_below_minimum_length(String value) {
		assertThatExceptionOfType(InvalidCorrectionFieldException.class)
				.isThrownBy(() -> DocumentCorrectionValidator.validateIssuingEntity(value))
				.withMessage("Los datos del documento no son válidos")
				.satisfies(exception -> {
					assertThat(exception.field()).isEqualTo("issuing_entity");
					assertThat(exception.fieldMessage())
							.isEqualTo("Debe tener entre 3 y 100 caracteres");
				});
	}

	@Test
	void should_reject_an_issuing_entity_above_maximum_length() {
		String value = "A".repeat(101);

		assertThatExceptionOfType(InvalidCorrectionFieldException.class)
				.isThrownBy(() -> DocumentCorrectionValidator.validateIssuingEntity(value))
				.withMessage("Los datos del documento no son válidos")
				.satisfies(exception -> {
					assertThat(exception.field()).isEqualTo("issuing_entity");
					assertThat(exception.fieldMessage())
							.isEqualTo("Debe tener entre 3 y 100 caracteres");
				});
	}

	@Test
	void should_accept_a_valid_period() {
		LocalDate issueDate = TODAY.minusDays(30);
		LocalDate expirationDate = TODAY.plusDays(365);

		ValidityPeriod result = DocumentCorrectionValidator.validateValidity(
				issueDate, expirationDate, TODAY);

		assertThat(result.issueDate()).isEqualTo(issueDate);
		assertThat(result.expirationDate()).isEqualTo(expirationDate);
	}

	@Test
	void should_accept_an_issue_date_equal_to_today() {
		LocalDate expirationDate = TODAY.plusDays(365);

		ValidityPeriod result = DocumentCorrectionValidator.validateValidity(
				TODAY, expirationDate, TODAY);

		assertThat(result.issueDate()).isEqualTo(TODAY);
	}

	@Test
	void should_reject_a_null_issue_date() {
		assertThatExceptionOfType(InvalidCorrectionFieldException.class)
				.isThrownBy(() -> DocumentCorrectionValidator.validateValidity(
						null, TODAY.plusDays(365), TODAY))
				.withMessage("Los datos del documento no son válidos")
				.satisfies(exception -> {
					assertThat(exception.field()).isEqualTo("issue_date");
					assertThat(exception.fieldMessage())
							.isEqualTo("La fecha de emisión es obligatoria");
				});
	}

	@Test
	void should_reject_a_future_issue_date() {
		assertThatExceptionOfType(BusinessRuleViolationException.class)
				.isThrownBy(() -> DocumentCorrectionValidator.validateValidity(
						TODAY.plusDays(1), TODAY.plusDays(365), TODAY))
				.withMessage("La fecha de emisión no puede ser futura");
	}

	@Test
	void should_reject_an_expiration_date_equal_to_issue_date() {
		assertThatExceptionOfType(BusinessRuleViolationException.class)
				.isThrownBy(() -> DocumentCorrectionValidator.validateValidity(
						TODAY, TODAY, TODAY))
				.withMessage("La fecha de vencimiento debe ser posterior a la fecha de emisión");
	}

	@Test
	void should_reject_an_expiration_date_before_issue_date() {
		assertThatExceptionOfType(BusinessRuleViolationException.class)
				.isThrownBy(() -> DocumentCorrectionValidator.validateValidity(
						TODAY, TODAY.minusDays(1), TODAY))
				.withMessage("La fecha de vencimiento debe ser posterior a la fecha de emisión");
	}

	@Test
	void should_accept_a_period_without_expiration_date() {
		LocalDate issueDate = TODAY.minusDays(30);

		ValidityPeriod result = DocumentCorrectionValidator.validateValidity(
				issueDate, null, TODAY);

		assertThat(result.issueDate()).isEqualTo(issueDate);
		assertThat(result.expirationDate()).isNull();
	}

	@Test
	void should_accept_an_already_expired_period() {
		LocalDate issueDate = TODAY.minusDays(365);
		LocalDate expirationDate = TODAY.minusDays(1);

		ValidityPeriod result = DocumentCorrectionValidator.validateValidity(
				issueDate, expirationDate, TODAY);

		assertThat(result.issueDate()).isEqualTo(issueDate);
		assertThat(result.expirationDate()).isEqualTo(expirationDate);
	}

}
