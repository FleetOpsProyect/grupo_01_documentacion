package co.edu.univalle.fleetops.document.service.application.port.in;

/**
 * Puerto de entrada: renovar un documento conservando el anterior como historial (HU-DOC-05).
 */
public interface RenewDocumentUseCase {

	/**
	 * @return el documento nuevo con su estado calculado
	 * @throws co.edu.univalle.fleetops.document.service.domain.exception.ResourceNotFoundException si el documento
	 * no existe (404)
	 * @throws co.edu.univalle.fleetops.document.service.domain.exception.DomainConflictException si el número ya
	 * existe para el tipo o el documento está REPLACED o CANCELLED (409)
	 * @throws co.edu.univalle.fleetops.document.service.domain.exception.BusinessRuleViolationException si el tipo
	 * no se renueva o los datos no cumplen sus reglas (422)
	 */
	DocumentView renew(RenewDocumentCommand command);

}
