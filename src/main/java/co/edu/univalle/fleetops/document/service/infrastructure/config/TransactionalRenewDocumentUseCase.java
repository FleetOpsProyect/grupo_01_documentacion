package co.edu.univalle.fleetops.document.service.infrastructure.config;

import java.util.Objects;

import org.springframework.transaction.support.TransactionTemplate;

import co.edu.univalle.fleetops.document.service.application.port.in.DocumentView;
import co.edu.univalle.fleetops.document.service.application.port.in.RenewDocumentCommand;
import co.edu.univalle.fleetops.document.service.application.port.in.RenewDocumentUseCase;

/**
 * Decorator: ejecuta la renovación en una sola transacción. El anterior en REPLACED, el documento nuevo, la auditoría
 * y el evento del outbox se confirman juntos o no se confirma ninguno (HU-DOC-05, criterio 8). El bloqueo de la fila
 * del anterior dura hasta el final de esta transacción.
 */
public final class TransactionalRenewDocumentUseCase implements RenewDocumentUseCase {

	private final RenewDocumentUseCase delegate;

	private final TransactionTemplate transactionTemplate;

	public TransactionalRenewDocumentUseCase(RenewDocumentUseCase delegate, TransactionTemplate transactionTemplate) {
		this.delegate = Objects.requireNonNull(delegate, "delegate");
		this.transactionTemplate = Objects.requireNonNull(transactionTemplate, "transactionTemplate");
	}

	@Override
	public DocumentView renew(RenewDocumentCommand command) {
		return this.transactionTemplate.execute(status -> this.delegate.renew(command));
	}

}
