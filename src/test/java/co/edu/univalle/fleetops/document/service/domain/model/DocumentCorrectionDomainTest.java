package co.edu.univalle.fleetops.document.service.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;

import co.edu.univalle.fleetops.document.service.domain.service.DocumentStatusCalculator;
import co.edu.univalle.fleetops.document.service.domain.exception.BusinessRuleViolationException;
import co.edu.univalle.fleetops.document.service.domain.exception.DomainConflictException;
import co.edu.univalle.fleetops.document.service.domain.exception.InvalidCorrectionFieldException;
import co.edu.univalle.fleetops.document.service.domain.event.DocumentExpired;
import co.edu.univalle.fleetops.document.service.domain.event.DocumentRenewed;
import co.edu.univalle.fleetops.document.service.domain.event.DomainEvent;
import co.edu.univalle.fleetops.document.service.domain.event.RenewalOrigin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class DocumentCorrectionDomainTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 10, 26);

	private static final Instant CREATED_AT = Instant.parse("2026-10-01T15:04:05Z");

	private static final Instant NOW = Instant.parse("2026-10-26T15:04:05Z");

	private static final UUID DOCUMENT_ID =
			UUID.fromString("019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f");

	private static final UUID PREVIOUS_DOCUMENT_ID =
			UUID.fromString("01960000-0000-7000-8000-000000000002");

	private static final OwnerRef VEHICLE = new OwnerRef(OwnerType.VEHICLE,
			UUID.fromString("01960000-0000-7000-8000-000000000001"));

	private static final OwnerRef DRIVER = new OwnerRef(OwnerType.DRIVER,
			UUID.fromString("01960000-0000-7000-8000-000000000101"));

	private static final DocumentTypeRules SOAT = new DocumentTypeRules(
			DocumentTypeCode.SOAT, OwnerType.VEHICLE, true, true, true, true);

	private static final DocumentTypeRules PROPERTY_CARD = new DocumentTypeRules(
			DocumentTypeCode.PROPERTY_CARD, OwnerType.VEHICLE, false, true, false, true);

	private static final DocumentTypeRules DRIVER_LICENSE = new DocumentTypeRules(
			DocumentTypeCode.DRIVER_LICENSE, OwnerType.DRIVER, true, true, true, true);

	private final DocumentStatusCalculator calculator = new DocumentStatusCalculator(30);

	private Document createDocument(DocumentTypeRules rules,
									DocumentStatus status, LocalDate expirationDate) {

		OwnerRef owner = (rules.ownerType() == OwnerType.DRIVER)
				? DRIVER : VEHICLE;

		LicenseCategory category = (rules.code() == DocumentTypeCode.DRIVER_LICENSE)
				? new LicenseCategory("C1") : null;

		DocumentRegistration registration = new DocumentRegistration(
				DOCUMENT_ID,
				owner,
				new DocumentNumber("AT-1300-0045-2026"),
				"Seguros Demo S.A.",
				new ValidityPeriod(TODAY.minusDays(365), expirationDate),
				category);

		return Document.reconstitute(
				registration,
				rules.code(),
				status,
				CREATED_AT,
				CREATED_AT,
				PREVIOUS_DOCUMENT_ID,
				null,
				null);
	}

	@Test
	void should_correct_only_the_document_number() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("SOAT-98765"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		Document corrected = original.correct(
				correction, SOAT, this.calculator, TODAY, NOW);

		assertThat(corrected.documentNumber().value()).isEqualTo("SOAT-98765");

		assertThat(corrected.issuingEntity()).isEqualTo(original.issuingEntity());
		assertThat(corrected.validity()).isEqualTo(original.validity());
		assertThat(corrected.licenseCategory()).isEqualTo(original.licenseCategory());
		assertThat(corrected.status()).isEqualTo(original.status());

		assertThat(original.documentNumber().value())
				.isEqualTo("AT-1300-0045-2026");
	}

	@Test
	void should_correct_only_the_issuing_entity() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.of("  Seguros Colombia  "),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		Document corrected = original.correct(
				correction, SOAT, this.calculator, TODAY, NOW);

		assertThat(corrected.issuingEntity()).isEqualTo("Seguros Colombia");
		assertThat(corrected.documentNumber()).isEqualTo(original.documentNumber());
		assertThat(corrected.validity()).isEqualTo(original.validity());
		assertThat(corrected.status()).isEqualTo(original.status());

		assertThat(original.issuingEntity()).isEqualTo("Seguros Demo S.A.");
	}

	@Test
	void should_correct_only_the_issue_date() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		LocalDate correctedIssueDate = TODAY.minusDays(30);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(correctedIssueDate),
				CorrectionField.absent(),
				CorrectionField.absent());

		Document corrected = original.correct(
				correction, SOAT, this.calculator, TODAY, NOW);

		assertThat(corrected.validity().issueDate()).isEqualTo(correctedIssueDate);

		assertThat(corrected.validity().expirationDate())
				.isEqualTo(original.validity().expirationDate());

		assertThat(corrected.status()).isEqualTo(original.status());

		assertThat(original.validity().issueDate()).isEqualTo(TODAY.minusDays(365));
	}

	@Test
	void should_correct_only_the_expiration_date() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		LocalDate correctedExpirationDate = TODAY.plusDays(180);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(correctedExpirationDate),
				CorrectionField.absent());

		Document corrected = original.correct(
				correction, SOAT, this.calculator, TODAY, NOW);

		assertThat(corrected.validity().expirationDate())
				.isEqualTo(correctedExpirationDate);

		assertThat(corrected.validity().issueDate())
				.isEqualTo(original.validity().issueDate());

		assertThat(corrected.status()).isEqualTo(DocumentStatus.VALID);

		assertThat(original.validity().expirationDate())
				.isEqualTo(TODAY.plusDays(365));
	}

	@Test
	void should_correct_the_driver_license_category() {
		Document original = createDocument(
				DRIVER_LICENSE, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of("B2"));

		Document corrected = original.correct(
				correction, DRIVER_LICENSE, this.calculator, TODAY, NOW);

		assertThat(corrected.licenseCategory())
				.isEqualTo(new LicenseCategory("B2"));

		assertThat(corrected.validity()).isEqualTo(original.validity());
		assertThat(corrected.owner()).isEqualTo(original.owner());
		assertThat(corrected.status()).isEqualTo(original.status());

		assertThat(original.licenseCategory())
				.isEqualTo(new LicenseCategory("C1"));
	}

	@Test
	void should_correct_multiple_fields_at_the_same_time() {
		Document original = createDocument(
				DRIVER_LICENSE, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("LIC-98765"),
				CorrectionField.of("Secretaría de Movilidad"),
				CorrectionField.of(TODAY.minusDays(10)),
				CorrectionField.of(TODAY.plusDays(730)),
				CorrectionField.of("B2"));

		Document corrected = original.correct(
				correction, DRIVER_LICENSE, this.calculator, TODAY, NOW);

		assertThat(corrected.documentNumber().value()).isEqualTo("LIC-98765");
		assertThat(corrected.issuingEntity()).isEqualTo("Secretaría de Movilidad");
		assertThat(corrected.validity().issueDate()).isEqualTo(TODAY.minusDays(10));
		assertThat(corrected.validity().expirationDate()).isEqualTo(TODAY.plusDays(730));
		assertThat(corrected.licenseCategory()).isEqualTo(new LicenseCategory("B2"));
		assertThat(corrected.status()).isEqualTo(DocumentStatus.VALID);
	}

	@Test
	void should_preserve_identity_and_historical_information() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.of("Seguros Colombia"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		Document corrected = original.correct(
				correction, SOAT, this.calculator, TODAY, NOW);

		assertThat(corrected).isNotSameAs(original);

		assertThat(corrected.id()).isEqualTo(original.id());
		assertThat(corrected.documentType()).isEqualTo(original.documentType());
		assertThat(corrected.owner()).isEqualTo(original.owner());

		assertThat(corrected.previousDocumentId())
				.isEqualTo(PREVIOUS_DOCUMENT_ID);

		assertThat(corrected.createdAt()).isEqualTo(CREATED_AT);
		assertThat(corrected.updatedAt()).isEqualTo(NOW);

		assertThat(corrected.cancellationReason()).isNull();
		assertThat(corrected.cancelledAt()).isNull();

		assertThat(original.updatedAt()).isEqualTo(CREATED_AT);
		assertThat(original.issuingEntity()).isEqualTo("Seguros Demo S.A.");
	}

	@Test
	void should_correct_a_property_card_without_expiration_date() {
		Document original = createDocument(
				PROPERTY_CARD, DocumentStatus.VALID, null);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("PROP-98765"),
				CorrectionField.of("Secretaría de Movilidad"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		Document corrected = original.correct(
				correction, PROPERTY_CARD, this.calculator, TODAY, NOW);

		assertThat(corrected.documentNumber().value()).isEqualTo("PROP-98765");
		assertThat(corrected.issuingEntity()).isEqualTo("Secretaría de Movilidad");

		assertThat(corrected.validity().expirationDate()).isNull();
		assertThat(corrected.validity().hasExpiration()).isFalse();
		assertThat(corrected.licenseCategory()).isNull();
		assertThat(corrected.status()).isEqualTo(DocumentStatus.VALID);
	}

	@ParameterizedTest
	@EnumSource(value = DocumentStatus.class,
			names = {"REPLACED", "CANCELLED"})
	void should_reject_correction_of_a_document_in_terminal_state(
			DocumentStatus status) {

		Document original = createDocument(
				SOAT, status, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.of("Seguros Colombia"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		assertThatExceptionOfType(DomainConflictException.class)
				.isThrownBy(() -> original.correct(
						correction, SOAT, this.calculator, TODAY, NOW))
				.withMessage("El documento no se puede modificar en su estado actual");
	}

	@Test
	void should_reject_a_correction_without_modifiable_fields() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		assertThatExceptionOfType(BusinessRuleViolationException.class)
				.isThrownBy(() -> original.correct(
						correction, SOAT, this.calculator, TODAY, NOW))
				.withMessage("Debe proporcionar al menos un campo modificable");
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"1234", "SOAT_12345"})
	void should_reject_an_invalid_corrected_document_number(String value) {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of(value),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		assertThatExceptionOfType(InvalidCorrectionFieldException.class)
				.isThrownBy(() -> original.correct(
						correction, SOAT, this.calculator, TODAY, NOW))
				.withMessage("Los datos del documento no son válidos")
				.satisfies(exception ->
						assertThat(exception.field()).isEqualTo("document_number"));

		assertThat(original.documentNumber().value())
				.isEqualTo("AT-1300-0045-2026");
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"AB", "   "})
	void should_reject_an_invalid_corrected_issuing_entity(String value) {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.of(value),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		assertThatExceptionOfType(InvalidCorrectionFieldException.class)
				.isThrownBy(() -> original.correct(
						correction, SOAT, this.calculator, TODAY, NOW))
				.withMessage("Los datos del documento no son válidos")
				.satisfies(exception ->
						assertThat(exception.field()).isEqualTo("issuing_entity"));

		assertThat(original.issuingEntity()).isEqualTo("Seguros Demo S.A.");
	}

	@Test
	void should_reject_a_future_corrected_issue_date() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(TODAY.plusDays(1)),
				CorrectionField.absent(),
				CorrectionField.absent());

		assertThatExceptionOfType(BusinessRuleViolationException.class)
				.isThrownBy(() -> original.correct(
						correction, SOAT, this.calculator, TODAY, NOW))
				.withMessage("La fecha de emisión no puede ser futura");
	}

	@Test
	void should_reject_an_explicitly_null_issue_date() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(null),
				CorrectionField.absent(),
				CorrectionField.absent());

		assertThatExceptionOfType(InvalidCorrectionFieldException.class)
				.isThrownBy(() -> original.correct(
						correction, SOAT, this.calculator, TODAY, NOW))
				.withMessage("Los datos del documento no son válidos")
				.satisfies(exception ->
						assertThat(exception.field()).isEqualTo("issue_date"));
	}

	@Test
	void should_reject_an_issue_date_after_the_original_expiration_date() {
		Document original = createDocument(
				SOAT, DocumentStatus.EXPIRED, TODAY.minusDays(30));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(TODAY.minusDays(15)),
				CorrectionField.absent(),
				CorrectionField.absent());

		assertThatExceptionOfType(BusinessRuleViolationException.class)
				.isThrownBy(() -> original.correct(
						correction, SOAT, this.calculator, TODAY, NOW))
				.withMessage("La fecha de vencimiento debe ser posterior a la fecha de emisión");
	}

	@Test
	void should_reject_an_expiration_date_before_the_original_issue_date() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(TODAY.minusDays(366)),
				CorrectionField.absent());

		assertThatExceptionOfType(BusinessRuleViolationException.class)
				.isThrownBy(() -> original.correct(
						correction, SOAT, this.calculator, TODAY, NOW))
				.withMessage("La fecha de vencimiento debe ser posterior a la fecha de emisión");
	}

	@Test
	void should_reject_removing_the_expiration_date_of_a_soat() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(null),
				CorrectionField.absent());

		assertThatExceptionOfType(BusinessRuleViolationException.class)
				.isThrownBy(() -> original.correct(
						correction, SOAT, this.calculator, TODAY, NOW))
				.withMessage("expiration_date es obligatoria para el tipo SOAT");
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	void should_reject_expiration_date_in_a_property_card(boolean nullValue) {
		Document original = createDocument(
				PROPERTY_CARD, DocumentStatus.VALID, null);

		LocalDate expirationDate = nullValue ? null : TODAY.plusDays(365);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(expirationDate),
				CorrectionField.absent());

		assertThatExceptionOfType(BusinessRuleViolationException.class)
				.isThrownBy(() -> original.correct(
						correction, PROPERTY_CARD, this.calculator, TODAY, NOW))
				.withMessage("El tipo PROPERTY_CARD no admite expiration_date");
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"B2"})
	void should_reject_license_category_in_a_soat(String category) {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(category));

		assertThatExceptionOfType(BusinessRuleViolationException.class)
				.isThrownBy(() -> original.correct(
						correction, SOAT, this.calculator, TODAY, NOW))
				.withMessage("license_category solo aplica a la licencia de conducción");
	}

	@ParameterizedTest
	@ValueSource(strings = {"B1,C2", "b2", "123", "ABC"})
	void should_reject_an_invalid_corrected_license_category(String category) {
		Document original = createDocument(
				DRIVER_LICENSE, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(category));

		assertThatExceptionOfType(BusinessRuleViolationException.class)
				.isThrownBy(() -> original.correct(
						correction, DRIVER_LICENSE, this.calculator, TODAY, NOW))
				.withMessageContaining("license_category debe ser una sola categoría");
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"   "})
	void should_reject_removing_the_license_category(String category) {
		Document original = createDocument(
				DRIVER_LICENSE, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(category));

		assertThatExceptionOfType(BusinessRuleViolationException.class)
				.isThrownBy(() -> original.correct(
						correction, DRIVER_LICENSE, this.calculator, TODAY, NOW))
				.withMessage("license_category es obligatoria");
	}

	@Test
	void should_reject_rules_from_a_different_document_type() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.of("Seguros Colombia"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		assertThatIllegalArgumentException()
				.isThrownBy(() -> original.correct(
						correction, DRIVER_LICENSE, this.calculator, TODAY, NOW))
				.withMessage("Las reglas no corresponden al tipo del documento");
	}

	@ParameterizedTest
	@CsvSource({
			"VALID, 365, 180, VALID",
			"VALID, 365, 15, EXPIRING_SOON",
			"VALID, 365, -1, EXPIRED",
			"EXPIRING_SOON, 15, 365, VALID",
			"EXPIRING_SOON, 15, 10, EXPIRING_SOON",
			"EXPIRING_SOON, 15, -1, EXPIRED",
			"EXPIRED, -30, 365, VALID",
			"EXPIRED, -30, 15, EXPIRING_SOON",
			"EXPIRED, -30, -1, EXPIRED"
	})
	void should_recalculate_status_when_expiration_date_changes(
			DocumentStatus originalStatus, int originalDays,
			int correctedDays, DocumentStatus expectedStatus) {

		LocalDate originalExpirationDate = TODAY.plusDays(originalDays);
		LocalDate correctedExpirationDate = TODAY.plusDays(correctedDays);

		Document original = createDocument(
				SOAT, originalStatus, originalExpirationDate);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(correctedExpirationDate),
				CorrectionField.absent());

		Document corrected = original.correct(
				correction, SOAT, this.calculator, TODAY, NOW);

		assertThat(corrected.status()).isEqualTo(expectedStatus);

		assertThat(corrected.validity().expirationDate())
				.isEqualTo(correctedExpirationDate);

		assertThat(original.status()).isEqualTo(originalStatus);

		assertThat(original.validity().expirationDate())
				.isEqualTo(originalExpirationDate);
	}

	@ParameterizedTest
	@CsvSource({
			"-1, EXPIRED",
			"0, EXPIRING_SOON",
			"1, EXPIRING_SOON",
			"30, EXPIRING_SOON",
			"31, VALID"
	})
	void should_recalculate_status_at_expiration_boundaries(
			int daysRemaining, DocumentStatus expectedStatus) {

		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(TODAY.plusDays(daysRemaining)),
				CorrectionField.absent());

		Document corrected = original.correct(
				correction, SOAT, this.calculator, TODAY, NOW);

		assertThat(corrected.status()).isEqualTo(expectedStatus);
	}

	@Test
	void should_preserve_persisted_status_when_expiration_date_is_omitted() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.minusDays(1));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.of("Seguros Colombia"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		Document corrected = original.correct(
				correction, SOAT, this.calculator, TODAY, NOW);

		assertThat(corrected.status()).isEqualTo(DocumentStatus.VALID);

		assertThat(corrected.validity().expirationDate())
				.isEqualTo(TODAY.minusDays(1));

		assertThat(corrected.issuingEntity()).isEqualTo("Seguros Colombia");
		assertThat(corrected.pullDomainEvents()).isEmpty();
		assertThat(original.pullDomainEvents()).isEmpty();
	}

	@Test
	void should_preserve_persisted_status_when_expiration_date_is_unchanged() {
		LocalDate expirationDate = TODAY.minusDays(1);

		Document original = createDocument(
				SOAT, DocumentStatus.VALID, expirationDate);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(expirationDate),
				CorrectionField.absent());

		Document corrected = original.correct(
				correction, SOAT, this.calculator, TODAY, NOW);

		assertThat(corrected.status()).isEqualTo(DocumentStatus.VALID);

		assertThat(corrected.validity().expirationDate())
				.isEqualTo(expirationDate);
		assertThat(corrected.pullDomainEvents()).isEmpty();
		assertThat(original.pullDomainEvents()).isEmpty();
	}

	@Test
	void should_reject_null_correction() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		assertThatNullPointerException()
				.isThrownBy(() -> original.correct(
						null, SOAT, this.calculator, TODAY, NOW))
				.withMessage("correction");
	}

	@Test
	void should_reject_null_document_type_rules() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("SOAT-98765"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		assertThatNullPointerException()
				.isThrownBy(() -> original.correct(
						correction, null, this.calculator, TODAY, NOW))
				.withMessage("rules");
	}

	@Test
	void should_reject_null_status_calculator() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("SOAT-98765"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		assertThatNullPointerException()
				.isThrownBy(() -> original.correct(
						correction, SOAT, null, TODAY, NOW))
				.withMessage("calculator");
	}

	@Test
	void should_reject_null_business_date() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("SOAT-98765"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		assertThatNullPointerException()
				.isThrownBy(() -> original.correct(
						correction, SOAT, this.calculator, null, NOW))
				.withMessage("today");
	}

	@Test
	void should_reject_null_current_instant() {
		Document original = createDocument(
				SOAT, DocumentStatus.VALID, TODAY.plusDays(365));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("SOAT-98765"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		assertThatNullPointerException()
				.isThrownBy(() -> original.correct(
						correction, SOAT, this.calculator, TODAY, null))
				.withMessage("now");
	}

	@ParameterizedTest
	@ValueSource(ints = {365, 15})
	void should_generate_document_renewed_when_document_recovers_validity(
			int correctedDays) {

		LocalDate originalExpirationDate = TODAY.minusDays(30);
		LocalDate correctedExpirationDate = TODAY.plusDays(correctedDays);

		Document original = createDocument(
				SOAT, DocumentStatus.EXPIRED, originalExpirationDate);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(correctedExpirationDate),
				CorrectionField.absent());

		Document corrected = original.correct(
				correction, SOAT, this.calculator, TODAY, NOW);

		List<DomainEvent> events = corrected.pullDomainEvents();

		assertThat(events).containsExactly(
				new DocumentRenewed(
						DOCUMENT_ID,
						DOCUMENT_ID,
						RenewalOrigin.CORRECTION,
						DocumentTypeCode.SOAT,
						original.owner(),
						originalExpirationDate,
						correctedExpirationDate,
						NOW));

		assertThat(original.pullDomainEvents()).isEmpty();

		assertThat(corrected.previousDocumentId())
				.isEqualTo(PREVIOUS_DOCUMENT_ID);
	}

	@ParameterizedTest
	@CsvSource({
			"VALID, 365",
			"EXPIRING_SOON, 15"
	})
	void should_generate_document_expired_when_document_loses_validity(
			DocumentStatus originalStatus, int originalDays) {

		LocalDate originalExpirationDate = TODAY.plusDays(originalDays);
		LocalDate correctedExpirationDate = TODAY.minusDays(1);

		Document original = createDocument(
				SOAT, originalStatus, originalExpirationDate);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(correctedExpirationDate),
				CorrectionField.absent());

		Document corrected = original.correct(
				correction, SOAT, this.calculator, TODAY, NOW);

		List<DomainEvent> events = corrected.pullDomainEvents();

		assertThat(events).containsExactly(
				new DocumentExpired(
						DOCUMENT_ID,
						DocumentTypeCode.SOAT,
						original.owner(),
						correctedExpirationDate,
						NOW));

		assertThat(original.pullDomainEvents()).isEmpty();
	}

	@ParameterizedTest
	@CsvSource({
			"VALID, 365, 180",
			"VALID, 365, 15",
			"EXPIRING_SOON, 15, 365",
			"EXPIRING_SOON, 15, 10",
			"EXPIRED, -30, -1"
	})
	void should_not_generate_events_for_other_status_transitions(
			DocumentStatus originalStatus, int originalDays,
			int correctedDays) {

		Document original = createDocument(
				SOAT, originalStatus, TODAY.plusDays(originalDays));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(TODAY.plusDays(correctedDays)),
				CorrectionField.absent());

		Document corrected = original.correct(
				correction, SOAT, this.calculator, TODAY, NOW);

		assertThat(corrected.pullDomainEvents()).isEmpty();
		assertThat(original.pullDomainEvents()).isEmpty();
	}

	@Test
	void should_clear_correction_events_after_pulling_them() {
		Document original = createDocument(
				SOAT, DocumentStatus.EXPIRED, TODAY.minusDays(30));

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(TODAY.plusDays(365)),
				CorrectionField.absent());

		Document corrected = original.correct(
				correction, SOAT, this.calculator, TODAY, NOW);

		List<DomainEvent> events = corrected.pullDomainEvents();

		assertThat(events).hasSize(1);
		assertThat(events.get(0)).isInstanceOf(DocumentRenewed.class);

		assertThat(corrected.pullDomainEvents()).isEmpty();

		assertThat(events).hasSize(1);
	}

}
