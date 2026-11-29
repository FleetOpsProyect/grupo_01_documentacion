package co.edu.univalle.fleetops.document.service.infrastructure.adapter.out.persistence;

import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import co.edu.univalle.fleetops.document.service.application.port.out.IdGenerator;
import co.edu.univalle.fleetops.document.service.infrastructure.adapter.out.persistence.repository.IssuedAlertJpaRepository;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
class IssuedAlertPersistenceAdapterResetTest {

	private static final UUID DOCUMENT_ID =
			UUID.fromString("019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f");

	@Mock
	private IssuedAlertJpaRepository repository;

	@Mock
	private EntityManager entityManager;

	@Mock
	private IdGenerator idGenerator;

	@InjectMocks
	private IssuedAlertPersistenceAdapter adapter;

	@Test
	void should_reset_the_alerts_of_the_specified_document() {
		// Act
		this.adapter.reset(DOCUMENT_ID);

		// Assert
		verify(this.repository).deleteAlertsByDocumentId(DOCUMENT_ID);

		verifyNoMoreInteractions(
				this.repository, this.entityManager, this.idGenerator);
	}

	@Test
	void should_propagate_persistence_failure_when_resetting_alerts() {
		// Arrange
		DataAccessResourceFailureException failure =
				new DataAccessResourceFailureException(
						"No fue posible reiniciar las alertas");

		doThrow(failure).when(this.repository)
				.deleteAlertsByDocumentId(DOCUMENT_ID);

		// Act and Assert
		assertThatExceptionOfType(DataAccessResourceFailureException.class)
				.isThrownBy(() -> this.adapter.reset(DOCUMENT_ID))
				.isSameAs(failure);

		verify(this.repository).deleteAlertsByDocumentId(DOCUMENT_ID);

		verifyNoMoreInteractions(
				this.repository, this.entityManager, this.idGenerator);
	}

}
