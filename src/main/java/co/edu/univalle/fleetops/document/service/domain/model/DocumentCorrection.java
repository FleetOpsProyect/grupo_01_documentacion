package co.edu.univalle.fleetops.document.service.domain.model;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Datos de una corrección parcial de un documento (HU-DOC-04).
 *
 * @param documentNumber número del documento
 * @param issuingEntity entidad emisora
 * @param issueDate fecha de emisión
 * @param expirationDate fecha de vencimiento
 * @param licenseCategory categoría de la licencia
 */
public record DocumentCorrection(
		CorrectionField<String> documentNumber,
		CorrectionField<String> issuingEntity,
		CorrectionField<LocalDate> issueDate,
		CorrectionField<LocalDate> expirationDate,
		CorrectionField<String> licenseCategory) {

	public DocumentCorrection {
		Objects.requireNonNull(documentNumber, "documentNumber");
		Objects.requireNonNull(issuingEntity, "issuingEntity");
		Objects.requireNonNull(issueDate, "issueDate");
		Objects.requireNonNull(expirationDate, "expirationDate");
		Objects.requireNonNull(licenseCategory, "licenseCategory");
	}

	/**
	 * Indica si la corrección contiene algún campo modificable.
	 * @return true si se proporcionó al menos un campo
	 */
	public boolean hasChanges() {
		return this.documentNumber.present()
				|| this.issuingEntity.present()
				|| this.issueDate.present()
				|| this.expirationDate.present()
				|| this.licenseCategory.present();
	}

}
