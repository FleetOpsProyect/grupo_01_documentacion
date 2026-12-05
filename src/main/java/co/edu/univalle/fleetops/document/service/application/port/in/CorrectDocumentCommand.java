package co.edu.univalle.fleetops.document.service.application.port.in;

import java.util.UUID;

import co.edu.univalle.fleetops.document.service.domain.model.DocumentCorrection;

/**
 * Command: datos para corregir un documento (HU-DOC-04).
 *
 * @param documentId identificador del documento
 * @param correction campos que se desean corregir
 */
public record CorrectDocumentCommand(UUID documentId,
									 DocumentCorrection correction) {

}
