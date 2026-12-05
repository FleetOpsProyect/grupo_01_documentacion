package co.edu.univalle.fleetops.document.service.application.port.in;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Command: datos para renovar un documento (HU-DOC-05), sin tipos de HTTP. El tipo y el propietario se toman del
 * documento anterior.
 *
 * @param documentId documento que se renueva
 * @param documentNumber número del documento nuevo
 * @param issuingEntity entidad que lo expidió
 * @param issueDate fecha de inicio de vigencia
 * @param expirationDate fecha de vencimiento nueva
 * @param licenseCategory categoría de la licencia; solo en DRIVER_LICENSE
 */
public record RenewDocumentCommand(UUID documentId, String documentNumber, String issuingEntity, LocalDate issueDate,
		LocalDate expirationDate, String licenseCategory) {

}
