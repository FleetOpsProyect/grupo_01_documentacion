package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security;

import org.springframework.test.context.bean.override.mockito.MockitoBean;

import co.edu.univalle.fleetops.document.service.application.port.in.CancelDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.ComplianceUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.CorrectDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.GetDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.ListDocumentsUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.RegisterDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.RenewDocumentUseCase;

/**
 * Casos de uso simulados que necesita {@code DocumentController} en las pruebas de seguridad de la capa web.
 */
abstract class DocumentControllerMocks {

	@MockitoBean
	protected RegisterDocumentUseCase registerDocument;

	@MockitoBean
	protected GetDocumentUseCase getDocument;

	@MockitoBean
	protected ComplianceUseCase compliance;

	@MockitoBean
	protected ListDocumentsUseCase listDocuments;

	@MockitoBean
	protected CancelDocumentUseCase cancelDocument;

	@MockitoBean
	protected CorrectDocumentUseCase correctDocument;

	@MockitoBean
	protected RenewDocumentUseCase renewDocument;

}
