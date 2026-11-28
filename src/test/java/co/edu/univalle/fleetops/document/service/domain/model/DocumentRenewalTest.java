package co.edu.univalle.fleetops.document.service.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import co.edu.univalle.fleetops.document.service.domain.event.DocumentRenewed;
import co.edu.univalle.fleetops.document.service.domain.event.RenewalOrigin;
import co.edu.univalle.fleetops.document.service.domain.exception.BusinessRuleViolationException;
import co.edu.univalle.fleetops.document.service.domain.exception.DomainConflictException;
import co.edu.univalle.fleetops.document.service.domain.service.DocumentStatusCalculator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

/**
 * Renovación del agregado {@link Document} (HU-DOC-05).
 */
class DocumentRenewalTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 10, 26);

	private static final Instant CREATED_AT = Instant.parse("2025-10-01T15:00:00Z");

	private static final Instant NOW = Instant.parse("2026-10-26T15:04:05Z");

	private static final UUID PREVIOUS_ID = UUID.fromString("019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f");

	private static final UUID RENEWED_ID = UUID.fromString("019a3b10-2c4d-7e5f-8a6b-7c8d9e0f1a2b");

	private static final OwnerRef VEHICLE = new OwnerRef(OwnerType.VEHICLE,
			UUID.fromString("01960000-0000-7000-8000-000000000001"));

	private static final OwnerRef DRIVER = new OwnerRef(OwnerType.DRIVER,
			UUID.fromString("01960000-0000-7000-8000-000000000101"));

	private static final DocumentTypeRules SOAT = new DocumentTypeRules(DocumentTypeCode.SOAT, OwnerType.VEHICLE,
			true, true, true, true);

	private static final DocumentTypeRules DRIVER_LICENSE = new DocumentTypeRules(DocumentTypeCode.DRIVER_LICENSE,
			OwnerType.DRIVER, true, true, true, true);

	private static final DocumentTypeRules PROPERTY_CARD = new DocumentTypeRules(DocumentTypeCode.PROPERTY_CARD,
			OwnerType.VEHICLE, false, true, false, true);

	private static final LocalDate PREVIOUS_EXPIRATION = LocalDate.of(2027, 9, 30);

	private final DocumentStatusCalculator calculator = new DocumentStatusCalculator(30);

	@Test
	void should_replace_the_previous_document_and_create_the_new_one_linked_to_it() {
		// Arrange
		Document previous = soat(DocumentStatus.VALID, PREVIOUS_EXPIRATION);

		// Act
		DocumentRenewal renewal = previous.renew(renewalData(VEHICLE, LocalDate.of(2028, 9, 24), null), SOAT,
				this.calculator, TODAY, NOW);

		// Assert (criterio 8)
		Document renewed = renewal.renewed();
		assertThat(renewed.id()).isEqualTo(RENEWED_ID);
		assertThat(renewed.previousDocumentId()).isEqualTo(PREVIOUS_ID);
		assertThat(renewed.documentType()).isEqualTo(DocumentTypeCode.SOAT);
		assertThat(renewed.owner()).isEqualTo(VEHICLE);
		assertThat(renewed.documentNumber().value()).isEqualTo("AT-1300-0099-2027");
		assertThat(renewed.issuingEntity()).isEqualTo("Seguros Demo S.A.");
		assertThat(renewed.status()).isEqualTo(DocumentStatus.VALID);
		assertThat(renewed.createdAt()).isEqualTo(NOW);
		assertThat(renewed.updatedAt()).isEqualTo(NOW);
		assertThat(renewed.cancellationReason()).isNull();
		assertThat(renewed.cancelledAt()).isNull();
		Document replaced = renewal.replaced();
		assertThat(replaced.id()).isEqualTo(PREVIOUS_ID);
		assertThat(replaced.status()).isEqualTo(DocumentStatus.REPLACED);
		assertThat(replaced.documentNumber()).isEqualTo(previous.documentNumber());
		assertThat(replaced.validity()).isEqualTo(previous.validity());
		assertThat(replaced.createdAt()).isEqualTo(CREATED_AT);
		assertThat(replaced.updatedAt()).isEqualTo(NOW);
		assertThat(renewal.previousStatus()).isEqualTo(DocumentStatus.VALID);
		// El documento original no cambia
		assertThat(previous.status()).isEqualTo(DocumentStatus.VALID);
	}

	@Test
	void should_emit_document_renewed_with_both_expiration_dates() {
		// Arrange
		Document previous = soat(DocumentStatus.VALID, PREVIOUS_EXPIRATION);

		// Act
		DocumentRenewal renewal = previous.renew(renewalData(VEHICLE, LocalDate.of(2028, 9, 24), null), SOAT,
				this.calculator, TODAY, NOW);

		// Assert (criterio 9)
		assertThat(renewal.renewed().pullDomainEvents()).singleElement()
			.isEqualTo(new DocumentRenewed(RENEWED_ID, PREVIOUS_ID, RenewalOrigin.RENEWAL, DocumentTypeCode.SOAT,
					VEHICLE, PREVIOUS_EXPIRATION, LocalDate.of(2028, 9, 24), NOW));
		assertThat(renewal.replaced().pullDomainEvents()).isEmpty();
	}

	@Test
	void should_renew_an_expired_document_and_calculate_the_new_status_with_the_single_rule() {
		// Arrange
		Document previous = soat(DocumentStatus.EXPIRED, TODAY.minusDays(5));

		// Act
		DocumentRenewal renewal = previous.renew(renewalData(VEHICLE, TODAY.plusDays(10), null), SOAT,
				this.calculator, TODAY, NOW);

		// Assert (criterios 6 y 8)
		assertThat(renewal.previousStatus()).isEqualTo(DocumentStatus.EXPIRED);
		assertThat(renewal.renewed().status()).isEqualTo(DocumentStatus.EXPIRING_SOON);
	}

	@Test
	void should_renew_a_driver_license_with_its_category() {
		// Arrange
		Document previous = Document.reconstitute(new DocumentRegistration(PREVIOUS_ID, DRIVER,
				new DocumentNumber("LIC-1020304050"), "Secretaría de Movilidad de Cali",
				new ValidityPeriod(LocalDate.of(2016, 3, 1), LocalDate.of(2026, 11, 1)), new LicenseCategory("C1")),
				DocumentTypeCode.DRIVER_LICENSE, DocumentStatus.EXPIRING_SOON, CREATED_AT, CREATED_AT, null, null,
				null);

		// Act
		DocumentRenewal renewal = previous.renew(renewalData(DRIVER, LocalDate.of(2036, 11, 1),
				new LicenseCategory("C2")), DRIVER_LICENSE, this.calculator, TODAY, NOW);

		// Assert (criterio 1)
		assertThat(renewal.renewed().licenseCategory()).isEqualTo(new LicenseCategory("C2"));
		assertThat(renewal.replaced().licenseCategory()).isEqualTo(new LicenseCategory("C1"));
	}

	@ParameterizedTest
	@EnumSource(value = DocumentStatus.class, names = { "REPLACED", "CANCELLED" })
	void should_reject_a_document_that_is_no_longer_active(DocumentStatus status) {
		// Arrange
		Document previous = soat(status, PREVIOUS_EXPIRATION);

		// Act + Assert (criterio 6)
		assertThatExceptionOfType(DomainConflictException.class)
			.isThrownBy(() -> previous.renew(renewalData(VEHICLE, LocalDate.of(2028, 9, 24), null), SOAT,
					this.calculator, TODAY, NOW))
			.withMessage("Solo se pueden renovar documentos vigentes, por vencer o vencidos");
	}

	@Test
	void should_reject_the_property_card() {
		// Arrange
		Document previous = Document.reconstitute(new DocumentRegistration(PREVIOUS_ID, VEHICLE,
				new DocumentNumber("TP-998877"), "Tránsito de Cali", new ValidityPeriod(LocalDate.of(2020, 5, 10),
						null), null), DocumentTypeCode.PROPERTY_CARD, DocumentStatus.VALID, CREATED_AT, CREATED_AT,
				null, null, null);

		// Act + Assert (criterio 4, ADR-DOC-10)
		assertThatExceptionOfType(BusinessRuleViolationException.class)
			.isThrownBy(() -> previous.renew(renewalData(VEHICLE, LocalDate.of(2028, 9, 24), null), PROPERTY_CARD,
					this.calculator, TODAY, NOW))
			.withMessage("La tarjeta de propiedad no se renueva");
	}

	@Test
	void should_reject_any_other_type_that_the_catalog_marks_as_not_renewable() {
		// Arrange
		Document previous = soat(DocumentStatus.VALID, PREVIOUS_EXPIRATION);
		DocumentTypeRules notRenewable = new DocumentTypeRules(DocumentTypeCode.SOAT, OwnerType.VEHICLE, true, true,
				false, true);

		// Act + Assert (ADR-DOC-10: la regla sale del catálogo)
		assertThatExceptionOfType(BusinessRuleViolationException.class)
			.isThrownBy(() -> previous.renew(renewalData(VEHICLE, LocalDate.of(2028, 9, 24), null), notRenewable,
					this.calculator, TODAY, NOW))
			.withMessage("El tipo de documento SOAT no se renueva");
	}

	@Test
	void should_reject_a_missing_expiration_date() {
		// Arrange
		Document previous = soat(DocumentStatus.VALID, PREVIOUS_EXPIRATION);

		// Act + Assert (criterio 3)
		assertThatExceptionOfType(BusinessRuleViolationException.class)
			.isThrownBy(() -> previous.renew(renewalData(VEHICLE, null, null), SOAT, this.calculator, TODAY, NOW))
			.withMessage("expiration_date es obligatoria para el tipo SOAT");
	}

	@Test
	void should_reject_a_license_without_category() {
		// Arrange
		Document previous = Document.reconstitute(new DocumentRegistration(PREVIOUS_ID, DRIVER,
				new DocumentNumber("LIC-1020304050"), "Secretaría de Movilidad de Cali",
				new ValidityPeriod(LocalDate.of(2016, 3, 1), LocalDate.of(2026, 11, 1)), new LicenseCategory("C1")),
				DocumentTypeCode.DRIVER_LICENSE, DocumentStatus.VALID, CREATED_AT, CREATED_AT, null, null, null);

		// Act + Assert (criterio 1)
		assertThatExceptionOfType(BusinessRuleViolationException.class)
			.isThrownBy(() -> previous.renew(renewalData(DRIVER, LocalDate.of(2036, 11, 1), null), DRIVER_LICENSE,
					this.calculator, TODAY, NOW))
			.withMessage("license_category es obligatoria para el tipo DRIVER_LICENSE");
	}

	@Test
	void should_reject_a_blank_issuing_entity() {
		// Arrange
		Document previous = soat(DocumentStatus.VALID, PREVIOUS_EXPIRATION);
		DocumentRegistration data = new DocumentRegistration(RENEWED_ID, VEHICLE, new DocumentNumber("AT-99999"),
				"  ", new ValidityPeriod(LocalDate.of(2026, 10, 25), LocalDate.of(2028, 9, 24)), null);

		// Act + Assert (criterio 3)
		assertThatExceptionOfType(BusinessRuleViolationException.class)
			.isThrownBy(() -> previous.renew(data, SOAT, this.calculator, TODAY, NOW))
			.withMessage("issuing_entity es obligatoria");
	}

	@Test
	void should_reject_a_future_issue_date() {
		// Arrange
		Document previous = soat(DocumentStatus.VALID, PREVIOUS_EXPIRATION);
		DocumentRegistration data = new DocumentRegistration(RENEWED_ID, VEHICLE, new DocumentNumber("AT-99999"),
				"Seguros Demo S.A.", new ValidityPeriod(TODAY.plusDays(1), LocalDate.of(2028, 9, 24)), null);

		// Act + Assert (criterio 3: HU-DOC-01, criterio 3)
		assertThatExceptionOfType(BusinessRuleViolationException.class)
			.isThrownBy(() -> previous.renew(data, SOAT, this.calculator, TODAY, NOW))
			.withMessage("La fecha de emisión no puede ser futura");
	}

	@Test
	void should_reject_an_expiration_date_that_is_not_later_than_the_previous_one() {
		// Arrange
		Document previous = soat(DocumentStatus.VALID, PREVIOUS_EXPIRATION);

		// Act + Assert (criterio 5)
		assertThatExceptionOfType(BusinessRuleViolationException.class)
			.isThrownBy(() -> previous.renew(renewalData(VEHICLE, PREVIOUS_EXPIRATION, null), SOAT, this.calculator,
					TODAY, NOW))
			.withMessage("La nueva fecha de vencimiento debe ser posterior a la del documento anterior");
	}

	@Test
	void should_reject_an_expiration_date_that_is_not_in_the_future() {
		// Arrange: el anterior venció hace 10 días y la nueva fecha es hoy, posterior a la anterior pero no futura
		Document previous = soat(DocumentStatus.EXPIRED, TODAY.minusDays(10));
		DocumentRegistration data = new DocumentRegistration(RENEWED_ID, VEHICLE, new DocumentNumber("AT-99999"),
				"Seguros Demo S.A.", new ValidityPeriod(TODAY.minusDays(30), TODAY), null);

		// Act + Assert (criterio 5)
		assertThatExceptionOfType(BusinessRuleViolationException.class)
			.isThrownBy(() -> previous.renew(data, SOAT, this.calculator, TODAY, NOW))
			.withMessage("La nueva fecha de vencimiento debe ser futura");
	}

	@Test
	void should_refuse_data_of_another_owner() {
		// Arrange
		Document previous = soat(DocumentStatus.VALID, PREVIOUS_EXPIRATION);
		OwnerRef otherVehicle = new OwnerRef(OwnerType.VEHICLE,
				UUID.fromString("01960000-0000-7000-8000-000000000002"));

		// Act + Assert: el servicio siempre usa el propietario del anterior; otro es un error de programación
		assertThatIllegalArgumentException()
			.isThrownBy(() -> previous.renew(renewalData(otherVehicle, LocalDate.of(2028, 9, 24), null), SOAT,
					this.calculator, TODAY, NOW))
			.withMessage("La renovación conserva el tipo y el propietario del documento");
	}

	@Test
	void should_refuse_the_rules_of_another_type() {
		// Arrange
		Document previous = soat(DocumentStatus.VALID, PREVIOUS_EXPIRATION);
		DocumentTypeRules inspection = new DocumentTypeRules(DocumentTypeCode.TECHNICAL_INSPECTION,
				OwnerType.VEHICLE, true, true, true, true);

		// Act + Assert
		assertThatIllegalArgumentException()
			.isThrownBy(() -> previous.renew(renewalData(VEHICLE, LocalDate.of(2028, 9, 24), null), inspection,
					this.calculator, TODAY, NOW));
	}

	@Test
	void should_reject_missing_arguments() {
		Document previous = soat(DocumentStatus.VALID, PREVIOUS_EXPIRATION);
		DocumentRegistration data = renewalData(VEHICLE, LocalDate.of(2028, 9, 24), null);
		assertThatNullPointerException().isThrownBy(() -> previous.renew(null, SOAT, this.calculator, TODAY, NOW))
			.withMessage("registration");
		assertThatNullPointerException().isThrownBy(() -> previous.renew(data, SOAT, this.calculator, null, NOW))
			.withMessage("today");
		assertThatNullPointerException()
			.isThrownBy(() -> new DocumentRenewal(null, previous, previous))
			.withMessage("previousStatus");
	}

	@Test
	void should_describe_the_renewal_conflicts() {
		assertThat(Document.renewalNumberConflict()).isInstanceOf(DomainConflictException.class)
			.hasMessage("Ya existe un documento con ese tipo y número");
		assertThat(Document.notRenewableStatusConflict()).isInstanceOf(DomainConflictException.class)
			.hasMessage("Solo se pueden renovar documentos vigentes, por vencer o vencidos");
	}

	private static Document soat(DocumentStatus status, LocalDate expirationDate) {
		return Document.reconstitute(new DocumentRegistration(PREVIOUS_ID, VEHICLE,
				new DocumentNumber("AT-1300-0045-2026"), "Seguros Demo S.A.",
				new ValidityPeriod(expirationDate.minusYears(1), expirationDate), null), DocumentTypeCode.SOAT,
				status, CREATED_AT, CREATED_AT, null, null, null);
	}

	private static DocumentRegistration renewalData(OwnerRef owner, LocalDate expirationDate,
			LicenseCategory category) {
		return new DocumentRegistration(RENEWED_ID, owner, new DocumentNumber("AT-1300-0099-2027"),
				" Seguros Demo S.A. ", new ValidityPeriod(LocalDate.of(2026, 10, 25), expirationDate), category);
	}

}
