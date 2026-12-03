package co.edu.univalle.fleetops.document.service.infrastructure.config;

import java.util.Objects;

import org.springframework.transaction.support.TransactionTemplate;

import co.edu.univalle.fleetops.document.service.application.port.in.CorrectDocumentCommand;
import co.edu.univalle.fleetops.document.service.application.port.in.CorrectDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.DocumentView;

/**
 * Decorator: ejecuta la corrección en una sola transacción (HU-DOC-04).
 * El documento, las alertas, la auditoría y los eventos del outbox
 * se confirman juntos o no se confirma ninguno.
 * Mantiene el servicio de aplicación libre de Spring.
 */
public final class TransactionalCorrectDocumentUseCase
		implements CorrectDocumentUseCase {

	private final CorrectDocumentUseCase delegate;

	private final TransactionTemplate transactionTemplate;

	public TransactionalCorrectDocumentUseCase(
			CorrectDocumentUseCase delegate,
			TransactionTemplate transactionTemplate) {

		this.delegate = Objects.requireNonNull(delegate, "delegate");
		this.transactionTemplate = Objects.requireNonNull(
				transactionTemplate, "transactionTemplate");
	}

	@Override
	public DocumentView correct(CorrectDocumentCommand command) {
		return this.transactionTemplate.execute(
				status -> this.delegate.correct(command));
	}

}
