package co.edu.univalle.fleetops.document.service.application.port.in;

/**
 * Puerto de entrada: corregir los datos de un documento (HU-DOC-04).
 */
public interface CorrectDocumentUseCase {

	/**
	 * Corrige un documento conservando su identidad e historial.
	 *
	 * @param command datos de la corrección
	 * @return documento corregido
	 * @throws co.edu.univalle.fleetops.document.service.domain.exception.ResourceNotFoundException
	 * si el documento no existe
	 * @throws co.edu.univalle.fleetops.document.service.domain.exception.DomainConflictException
	 * si el documento no permite modificaciones o el número está reservado
	 * @throws co.edu.univalle.fleetops.document.service.domain.exception.BusinessRuleViolationException
	 * si los datos de la corrección no son válidos
	 */
	DocumentView correct(CorrectDocumentCommand command);

}
