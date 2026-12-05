package co.edu.univalle.fleetops.document.service.application.port.in;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import co.edu.univalle.fleetops.document.service.domain.model.CorrectionField;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentCorrection;

import static org.assertj.core.api.Assertions.assertThat;

class CorrectDocumentCommandTest {

	@Test
	void should_preserve_document_id_and_correction() {
		// Arrange
		UUID documentId = UUID.fromString(
				"019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f");

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("DOC-98765"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		// Act
		CorrectDocumentCommand command =
				new CorrectDocumentCommand(documentId, correction);

		// Assert
		assertThat(command.documentId()).isEqualTo(documentId);
		assertThat(command.correction()).isSameAs(correction);
	}

}
