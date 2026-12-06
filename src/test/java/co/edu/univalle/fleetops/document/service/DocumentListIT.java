package co.edu.univalle.fleetops.document.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

import co.edu.univalle.fleetops.document.service.application.port.in.DocumentView;
import co.edu.univalle.fleetops.document.service.application.port.in.ListDocumentQuery;
import co.edu.univalle.fleetops.document.service.application.port.in.ListDocumentsUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.PageQuery;
import co.edu.univalle.fleetops.document.service.application.port.in.PageResult;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Prueba el listado general (HU-DOC-03) contra un PostgreSQL real en Docker. Las pruebas con repositorio simulado no
 * ejecutan el SQL, así que no detectan los filtros que PostgreSQL no puede resolver. Si Docker no está corriendo,
 * estas pruebas se saltan.
 *
 * <p>Cada prueba filtra por el propietario que ella misma crea, porque la base no permite borrar documentos.
 */
@SpringBootTest(properties = { "spring.jpa.hibernate.ddl-auto=validate",
		"spring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=true" })
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class DocumentListIT {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6-alpine3.24")
		.withCopyFileToContainer(MountableFile.forHostPath("database/document_schema.sql"),
				"/docker-entrypoint-initdb.d/01_document_schema.sql");

	private static final LocalDate TODAY = LocalDate.now(ZoneId.of("America/Bogota"));

	private static final PageQuery ALL = new PageQuery(0, 100);

	@Autowired
	private ListDocumentsUseCase useCase;

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void should_list_without_date_filters() {
		// Arrange
		UUID soat = insertDocument(TODAY.plusDays(10));
		UUID farAway = insertDocument(TODAY.plusDays(400));

		// Act
		PageResult<DocumentView> page = this.useCase.listDocuments(query(null, null));

		// Assert
		assertThat(mine(page, soat, farAway)).containsExactlyInAnyOrder(soat, farAway);
	}

	@Test
	void should_filter_by_both_ends_of_the_expiration_range_inclusively() {
		// Arrange
		UUID before = insertDocument(TODAY.plusDays(500));
		UUID onLowerLimit = insertDocument(TODAY.plusDays(510));
		UUID inside = insertDocument(TODAY.plusDays(515));
		UUID onUpperLimit = insertDocument(TODAY.plusDays(520));
		UUID after = insertDocument(TODAY.plusDays(525));

		// Act
		PageResult<DocumentView> page = this.useCase
			.listDocuments(query(TODAY.plusDays(510), TODAY.plusDays(520)));

		// Assert
		assertThat(mine(page, before, onLowerLimit, inside, onUpperLimit, after))
			.containsExactlyInAnyOrder(onLowerLimit, inside, onUpperLimit);
	}

	@Test
	void should_filter_with_only_the_lower_limit() {
		// Arrange
		UUID earlier = insertDocument(TODAY.plusDays(600));
		UUID later = insertDocument(TODAY.plusDays(620));

		// Act
		PageResult<DocumentView> page = this.useCase.listDocuments(query(TODAY.plusDays(610), null));

		// Assert
		assertThat(mine(page, earlier, later)).containsExactly(later);
	}

	@Test
	void should_filter_with_only_the_upper_limit() {
		// Arrange
		UUID earlier = insertDocument(TODAY.plusDays(700));
		UUID later = insertDocument(TODAY.plusDays(720));

		// Act
		PageResult<DocumentView> page = this.useCase.listDocuments(query(null, TODAY.plusDays(710)));

		// Assert
		assertThat(mine(page, earlier, later)).containsExactly(earlier);
	}

	private static ListDocumentQuery query(LocalDate from, LocalDate to) {
		return new ListDocumentQuery(OwnerType.VEHICLE, null, DocumentTypeCode.SOAT, null, from, to, ALL);
	}

	private static List<UUID> mine(PageResult<DocumentView> page, UUID... created) {
		Set<UUID> ids = Set.of(created);
		return page.content().stream().map(DocumentView::documentId).filter(ids::contains).toList();
	}

	private UUID insertDocument(LocalDate expirationDate) {
		UUID id = UUID.randomUUID();
		this.jdbc.update("""
				INSERT INTO document.documents (document_id, document_type, owner_type, owner_id, document_number,
				                                issuing_entity, issue_date, expiration_date, status)
				VALUES (?, 'SOAT', 'VEHICLE', ?, ?, 'Entidad de prueba', ?, ?, 'VALID')""", id, UUID.randomUUID(),
				"LST-" + id.toString().substring(0, 18), TODAY.minusYears(1), expirationDate);
		return id;
	}

}
