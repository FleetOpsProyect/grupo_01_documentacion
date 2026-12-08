package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import co.edu.univalle.fleetops.document.service.infrastructure.config.SecurityConfiguration;
import co.edu.univalle.fleetops.document.service.application.port.in.CancelDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.ComplianceUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.CorrectDocumentCommand;
import co.edu.univalle.fleetops.document.service.application.port.in.CorrectDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.RenewDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.DocumentView;
import co.edu.univalle.fleetops.document.service.application.port.in.GetDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.ListDocumentsUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.RegisterDocumentUseCase;
import co.edu.univalle.fleetops.document.service.domain.model.CorrectionField;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentCorrection;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentStatus;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;
import co.edu.univalle.fleetops.document.service.domain.exception.DomainConflictException;
import co.edu.univalle.fleetops.document.service.domain.exception.ResourceNotFoundException;
import co.edu.univalle.fleetops.document.service.domain.exception.BusinessRuleViolationException;
import co.edu.univalle.fleetops.document.service.domain.exception.InvalidCorrectionFieldException;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DocumentController.class)
@Import(SecurityConfiguration.class)
@ActiveProfiles("test")
class DocumentCorrectionControllerTest {

	private static final UUID DOCUMENT_ID =
			UUID.fromString("019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f");

	private static final UUID OWNER_ID =
			UUID.fromString("01960000-0000-7000-8000-000000000001");

	private static final UUID PREVIOUS_DOCUMENT_ID =
			UUID.fromString("01960000-0000-7000-8000-000000000002");

	private static final LocalDate ISSUE_DATE =
			LocalDate.of(2026, 10, 26);

	private static final LocalDate EXPIRATION_DATE =
			LocalDate.of(2027, 10, 26);

	private static final Instant CREATED =
			Instant.parse("2026-10-26T15:04:05Z");

	private static final Instant UPDATED =
			Instant.parse("2026-11-20T15:04:05Z");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private RegisterDocumentUseCase registerDocument;

	@MockitoBean
	private GetDocumentUseCase getDocument;

	@MockitoBean
	private ComplianceUseCase compliance;

	@MockitoBean
	private ListDocumentsUseCase listDocuments;

	@MockitoBean
	private CancelDocumentUseCase cancelDocument;

	@MockitoBean
	private CorrectDocumentUseCase correctDocument;

	@MockitoBean
	private RenewDocumentUseCase renewDocument;

	private static DocumentView correctedSoatView() {
		return new DocumentView(
				DOCUMENT_ID,
				DocumentTypeCode.SOAT,
				OwnerType.VEHICLE,
				OWNER_ID,
				"SOAT-98765",
				"Aseguradora Corregida",
				ISSUE_DATE,
				EXPIRATION_DATE,
				null,
				DocumentStatus.VALID,
				340,
				PREVIOUS_DOCUMENT_ID,
				null,
				null,
				CREATED,
				UPDATED);
	}

	private static CorrectDocumentCommand command(
			DocumentCorrection correction) {

		return new CorrectDocumentCommand(DOCUMENT_ID, correction);
	}

	@Test
	void should_respond_200_with_corrected_document() throws Exception {
		// Arrange
		String request = """
			{
				"document_number": "SOAT-98765",
				"issuing_entity": "Aseguradora Corregida",
				"issue_date": "2026-10-26",
				"expiration_date": "2027-10-26"
			}
			""";

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("SOAT-98765"),
				CorrectionField.of("Aseguradora Corregida"),
				CorrectionField.of(ISSUE_DATE),
				CorrectionField.of(EXPIRATION_DATE),
				CorrectionField.absent());

		CorrectDocumentCommand expectedCommand = command(correction);

		given(this.correctDocument.correct(expectedCommand))
				.willReturn(correctedSoatView());

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.document_id")
						.value(DOCUMENT_ID.toString()))
				.andExpect(jsonPath("$.document_type").value("SOAT"))
				.andExpect(jsonPath("$.owner_type").value("VEHICLE"))
				.andExpect(jsonPath("$.owner_id")
						.value(OWNER_ID.toString()))
				.andExpect(jsonPath("$.document_number").value("SOAT-98765"))
				.andExpect(jsonPath("$.issuing_entity")
						.value("Aseguradora Corregida"))
				.andExpect(jsonPath("$.issue_date").value("2026-10-26"))
				.andExpect(jsonPath("$.expiration_date").value("2027-10-26"))
				.andExpect(jsonPath("$.license_category").value(nullValue()))
				.andExpect(jsonPath("$.status").value("VALID"))
				.andExpect(jsonPath("$.days_remaining").value(340))
				.andExpect(jsonPath("$.previous_document_id")
						.value(PREVIOUS_DOCUMENT_ID.toString()))
				.andExpect(jsonPath("$.cancellation_reason").value(nullValue()))
				.andExpect(jsonPath("$.cancelled_at").value(nullValue()))
				.andExpect(jsonPath("$.created_at")
						.value("2026-10-26T10:04:05-05:00"))
				.andExpect(jsonPath("$.updated_at")
						.value("2026-11-20T10:04:05-05:00"));

		verify(this.correctDocument).correct(expectedCommand);

		verifyNoInteractions(
				this.registerDocument, this.getDocument,
				this.compliance, this.listDocuments,
				this.cancelDocument);
	}

	@Test
	void should_map_only_provided_fields_in_partial_correction()
			throws Exception {

		// Arrange
		String request = """
			{
				"issuing_entity": "Aseguradora Corregida"
			}
			""";

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.of("Aseguradora Corregida"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		CorrectDocumentCommand expectedCommand = command(correction);

		given(this.correctDocument.correct(expectedCommand))
				.willReturn(correctedSoatView());

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.issuing_entity")
						.value("Aseguradora Corregida"))
				.andExpect(jsonPath("$.document_number").value("SOAT-98765"))
				.andExpect(jsonPath("$.expiration_date").value("2027-10-26"));

		verify(this.correctDocument).correct(expectedCommand);
	}

	@Test
	void should_respond_200_when_driver_license_category_is_corrected()
			throws Exception {

		// Arrange
		String request = """
			{
				"license_category": "B2"
			}
			""";

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of("B2"));

		CorrectDocumentCommand expectedCommand = command(correction);

		DocumentView view = new DocumentView(
				DOCUMENT_ID,
				DocumentTypeCode.DRIVER_LICENSE,
				OwnerType.DRIVER,
				OWNER_ID,
				"LIC-12345",
				"Entidad de Transito",
				ISSUE_DATE,
				EXPIRATION_DATE,
				"B2",
				DocumentStatus.VALID,
				340,
				null,
				null,
				null,
				CREATED,
				UPDATED);

		given(this.correctDocument.correct(expectedCommand))
				.willReturn(view);

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.document_type").value("DRIVER_LICENSE"))
				.andExpect(jsonPath("$.owner_type").value("DRIVER"))
				.andExpect(jsonPath("$.document_number").value("LIC-12345"))
				.andExpect(jsonPath("$.license_category").value("B2"))
				.andExpect(jsonPath("$.status").value("VALID"))
				.andExpect(jsonPath("$.previous_document_id").value(nullValue()));

		verify(this.correctDocument).correct(expectedCommand);
	}

	@Test
	void should_respond_200_when_property_card_is_corrected()
			throws Exception {

		// Arrange
		String request = """
			{
				"document_number": "PROP-98765"
			}
			""";

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("PROP-98765"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		CorrectDocumentCommand expectedCommand = command(correction);

		DocumentView view = new DocumentView(
				DOCUMENT_ID,
				DocumentTypeCode.PROPERTY_CARD,
				OwnerType.VEHICLE,
				OWNER_ID,
				"PROP-98765",
				"Entidad de Transito",
				ISSUE_DATE,
				null,
				null,
				DocumentStatus.VALID,
				null,
				null,
				null,
				null,
				CREATED,
				UPDATED);

		given(this.correctDocument.correct(expectedCommand))
				.willReturn(view);

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.document_type").value("PROPERTY_CARD"))
				.andExpect(jsonPath("$.document_number").value("PROP-98765"))
				.andExpect(jsonPath("$.expiration_date").value(nullValue()))
				.andExpect(jsonPath("$.days_remaining").value(nullValue()))
				.andExpect(jsonPath("$.license_category").value(nullValue()))
				.andExpect(jsonPath("$.status").value("VALID"));

		verify(this.correctDocument).correct(expectedCommand);
	}

	@Test
	void should_return_updated_validity_when_expiration_date_is_corrected()
			throws Exception {

		// Arrange
		String request = """
			{
				"expiration_date": "2027-10-26"
			}
			""";

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(EXPIRATION_DATE),
				CorrectionField.absent());

		CorrectDocumentCommand expectedCommand = command(correction);

		given(this.correctDocument.correct(expectedCommand))
				.willReturn(correctedSoatView());

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.document_id")
						.value(DOCUMENT_ID.toString()))
				.andExpect(jsonPath("$.expiration_date").value("2027-10-26"))
				.andExpect(jsonPath("$.status").value("VALID"))
				.andExpect(jsonPath("$.days_remaining").value(340))
				.andExpect(jsonPath("$.previous_document_id")
						.value(PREVIOUS_DOCUMENT_ID.toString()))
				.andExpect(jsonPath("$.updated_at")
						.value("2026-11-20T10:04:05-05:00"));

		verify(this.correctDocument).correct(expectedCommand);
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"no-es-un-uuid",
			"12345",
			"019a2f4e-8b1c-7d2a-9e3f",
			"019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6g",
			"1-1-1-1-1"
	})
	void should_respond_400_when_document_id_is_not_a_uuid(
			String invalidId) throws Exception {

		// Arrange
		String request = """
			{
				"issuing_entity": "Aseguradora Corregida"
			}
			""";

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", invalidId)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.detail")
						.value("El identificador debe ser un UUID válido"));

		verifyNoInteractions(this.correctDocument);
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"{",
			"{\"document_number\":",
			"{\"document_number\": \"DOC-98765\"",
			"{\"document_number\": \"DOC-98765\",}"
	})
	void should_respond_400_when_correction_json_is_malformed(
			String malformedRequest) throws Exception {

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(malformedRequest))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400));

		verifyNoInteractions(this.correctDocument);
	}

	@Test
	void should_respond_404_when_document_does_not_exist()
			throws Exception {

		// Arrange
		String request = """
			{
				"issuing_entity": "Aseguradora Corregida"
			}
			""";

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.of("Aseguradora Corregida"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		CorrectDocumentCommand expectedCommand = command(correction);

		given(this.correctDocument.correct(expectedCommand))
				.willThrow(new ResourceNotFoundException(
						"Documento no encontrado"));

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.detail")
						.value("Documento no encontrado"));

		verify(this.correctDocument).correct(expectedCommand);
	}

	@Test
	void should_respond_409_when_document_cannot_be_modified()
			throws Exception {

		// Arrange
		String request = """
			{
				"issuing_entity": "Aseguradora Corregida"
			}
			""";

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.of("Aseguradora Corregida"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		CorrectDocumentCommand expectedCommand = command(correction);

		given(this.correctDocument.correct(expectedCommand))
				.willThrow(new DomainConflictException(
						"El documento no se puede modificar en su estado actual"));

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.status").value(409))
				.andExpect(jsonPath("$.detail").value(
						"El documento no se puede modificar en su estado actual"));

		verify(this.correctDocument).correct(expectedCommand);
	}

	@Test
	void should_respond_409_when_document_number_is_already_reserved()
			throws Exception {

		// Arrange
		String request = """
			{
				"document_number": "DOC-98765"
			}
			""";

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("DOC-98765"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		CorrectDocumentCommand expectedCommand = command(correction);

		given(this.correctDocument.correct(expectedCommand))
				.willThrow(new DomainConflictException(
						"Ya existe un documento con ese tipo y número"));

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.status").value(409))
				.andExpect(jsonPath("$.detail")
						.value("Ya existe un documento con ese tipo y número"));

		verify(this.correctDocument).correct(expectedCommand);
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"document_type",
			"owner_type",
			"owner_id"
	})
	void should_respond_422_when_document_type_or_owner_is_provided(
			String field) throws Exception {

		// Arrange
		String request = """
			{
				"%s": "nuevo-valor",
				"issuing_entity": "Aseguradora Corregida"
			}
			""".formatted(field);

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().is(422))
				.andExpect(jsonPath("$.status").value(422))
				.andExpect(jsonPath("$.detail").value(
						"El tipo y el propietario del documento no se pueden modificar"));

		verifyNoInteractions(this.correctDocument);
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"document_type",
			"owner_type",
			"owner_id"
	})
	void should_respond_422_when_immutable_field_is_explicitly_null(
			String field) throws Exception {

		// Arrange
		String request = """
			{
				"%s": null,
				"issuing_entity": "Aseguradora Corregida"
			}
			""".formatted(field);

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().is(422))
				.andExpect(jsonPath("$.detail").value(
						"El tipo y el propietario del documento no se pueden modificar"));

		verifyNoInteractions(this.correctDocument);
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"status",
			"previous_document_id",
			"document_id",
			"days_remaining",
			"created_at",
			"updated_at",
			"cancellation_reason",
			"cancelled_at",
			"unknown_field"
	})
	void should_respond_422_when_non_modifiable_field_is_provided(
			String field) throws Exception {

		// Arrange
		String request = """
			{
				"%s": null,
				"issuing_entity": "Aseguradora Corregida"
			}
			""".formatted(field);

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().is(422))
				.andExpect(jsonPath("$.status").value(422))
				.andExpect(jsonPath("$.detail")
						.value("El campo " + field + " no se puede modificar"));

		verifyNoInteractions(this.correctDocument);
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"{}",
			"null",
			""
	})
	void should_respond_422_when_correction_has_no_fields(
			String request) throws Exception {

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().is(422))
				.andExpect(jsonPath("$.status").value(422))
				.andExpect(jsonPath("$.detail")
						.value("Debe proporcionar al menos un campo modificable"));

		verifyNoInteractions(this.correctDocument);
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"[]",
			"[1, 2, 3]",
			"123",
			"true",
			"\"texto\""
	})
	void should_respond_422_when_request_is_not_a_json_object(
			String request) throws Exception {

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().is(422))
				.andExpect(jsonPath("$.status").value(422))
				.andExpect(jsonPath("$.detail")
						.value("El cuerpo de la solicitud debe ser un objeto JSON"));

		verifyNoInteractions(this.correctDocument);
	}

	private void expectInvalidField(
			String request, String field, String message)
			throws Exception {

		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().is(422))
				.andExpect(jsonPath("$.type").value("about:blank"))
				.andExpect(jsonPath("$.title").value("Datos inválidos"))
				.andExpect(jsonPath("$.status").value(422))
				.andExpect(jsonPath("$.detail")
						.value("Los datos del documento no son válidos"))
				.andExpect(jsonPath("$.instance")
						.value("/documents/" + DOCUMENT_ID))
				.andExpect(jsonPath("$.detalles.length()").value(1))
				.andExpect(jsonPath("$.detalles[0].campo").value(field))
				.andExpect(jsonPath("$.detalles[0].mensaje").value(message));
	}

	@ParameterizedTest
	@CsvSource({
			"document_number, 12345",
			"issuing_entity, true",
			"issue_date, 20261026",
			"expiration_date, false",
			"license_category, 2",
			"document_number, []",
			"issuing_entity, {}"
	})
	void should_respond_422_when_field_has_invalid_type(
			String field, String value) throws Exception {

		// Arrange
		String request = """
			{
				"%s": %s
			}
			""".formatted(field, value);

		// Act and Assert
		expectInvalidField(
				request, field, "Debe ser una cadena de texto");

		verifyNoInteractions(this.correctDocument);
	}

	@ParameterizedTest
	@CsvSource({
			"issue_date, 26/10/2026",
			"expiration_date, 26/10/2027",
			"issue_date, 2026-1-5",
			"expiration_date, 2027-10-26T10:00:00Z"
	})
	void should_respond_422_when_date_format_is_invalid(
			String field, String value) throws Exception {

		// Arrange
		String request = """
			{
				"%s": "%s"
			}
			""".formatted(field, value);

		// Act and Assert
		expectInvalidField(
				request, field, "Debe tener el formato YYYY-MM-DD");

		verifyNoInteractions(this.correctDocument);
	}

	@ParameterizedTest
	@CsvSource({
			"issue_date, 2026-02-30",
			"expiration_date, 2027-02-29",
			"issue_date, 2026-13-01",
			"expiration_date, 2027-04-31"
	})
	void should_respond_422_when_date_does_not_exist(
			String field, String value) throws Exception {

		// Arrange
		String request = """
			{
				"%s": "%s"
			}
			""".formatted(field, value);

		// Act and Assert
		expectInvalidField(
				request, field,
				"Debe tener el formato YYYY-MM-DD y ser una fecha válida");

		verifyNoInteractions(this.correctDocument);
	}

	@Test
	void should_respond_422_when_domain_rejects_document_number()
			throws Exception {

		// Arrange
		String request = """
			{
				"document_number": "AB"
			}
			""";

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of("AB"),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		CorrectDocumentCommand expectedCommand = command(correction);

		String message =
				"Debe contener entre 5 y 30 caracteres alfanuméricos o guiones";

		given(this.correctDocument.correct(expectedCommand))
				.willThrow(new InvalidCorrectionFieldException(
						"document_number", message));

		// Act and Assert
		expectInvalidField(request, "document_number", message);

		verify(this.correctDocument).correct(expectedCommand);
	}

	@Test
	void should_preserve_explicit_null_when_document_number_is_provided()
			throws Exception {

		// Arrange
		String request = """
			{
				"document_number": null
			}
			""";

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.of(null),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent());

		CorrectDocumentCommand expectedCommand = command(correction);

		String message =
				"Debe contener entre 5 y 30 caracteres alfanuméricos o guiones";

		given(this.correctDocument.correct(expectedCommand))
				.willThrow(new InvalidCorrectionFieldException(
						"document_number", message));

		// Act and Assert
		expectInvalidField(request, "document_number", message);

		verify(this.correctDocument).correct(expectedCommand);
	}

	@Test
	void should_preserve_explicit_null_when_issue_date_is_provided()
			throws Exception {

		// Arrange
		String request = """
			{
				"issue_date": null
			}
			""";

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(null),
				CorrectionField.absent(),
				CorrectionField.absent());

		CorrectDocumentCommand expectedCommand = command(correction);

		String message = "La fecha de emisión es obligatoria";

		given(this.correctDocument.correct(expectedCommand))
				.willThrow(new InvalidCorrectionFieldException(
						"issue_date", message));

		// Act and Assert
		expectInvalidField(request, "issue_date", message);

		verify(this.correctDocument).correct(expectedCommand);
	}

	@ParameterizedTest
	@CsvSource({
			"issue_date, 2028-01-01, La fecha de emisión no puede ser futura",
			"expiration_date, 2026-10-25, La fecha de vencimiento debe ser posterior a la fecha de emisión"
	})
	void should_respond_422_when_domain_rejects_date(
			String field, String value, String message) throws Exception {

		// Arrange
		String request = """
			{
				"%s": "%s"
			}
			""".formatted(field, value);

		LocalDate date = LocalDate.parse(value);

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				"issue_date".equals(field)
						? CorrectionField.of(date)
						: CorrectionField.absent(),
				"expiration_date".equals(field)
						? CorrectionField.of(date)
						: CorrectionField.absent(),
				CorrectionField.absent());

		CorrectDocumentCommand expectedCommand = command(correction);

		given(this.correctDocument.correct(expectedCommand))
				.willThrow(new BusinessRuleViolationException(message));

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().is(422))
				.andExpect(jsonPath("$.status").value(422))
				.andExpect(jsonPath("$.detail").value(message));

		verify(this.correctDocument).correct(expectedCommand);
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"{\"expiration_date\": \"2027-10-26\"}",
			"{\"expiration_date\": null}"
	})
	void should_respond_422_when_property_card_expiration_is_provided(
			String request) throws Exception {

		// Arrange
		LocalDate expiration = request.contains("null")
				? null : EXPIRATION_DATE;

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of(expiration),
				CorrectionField.absent());

		CorrectDocumentCommand expectedCommand = command(correction);

		given(this.correctDocument.correct(expectedCommand))
				.willThrow(new BusinessRuleViolationException(
						"El tipo PROPERTY_CARD no admite expiration_date"));

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().is(422))
				.andExpect(jsonPath("$.status").value(422))
				.andExpect(jsonPath("$.detail")
						.value("El tipo PROPERTY_CARD no admite expiration_date"));

		verify(this.correctDocument).correct(expectedCommand);
	}

	@Test
	void should_respond_422_when_license_category_does_not_apply()
			throws Exception {

		// Arrange
		String request = """
			{
				"license_category": "C1"
			}
			""";

		DocumentCorrection correction = new DocumentCorrection(
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.absent(),
				CorrectionField.of("C1"));

		CorrectDocumentCommand expectedCommand = command(correction);

		given(this.correctDocument.correct(expectedCommand))
				.willThrow(new BusinessRuleViolationException(
						"license_category solo aplica a la licencia de conducción"));

		// Act and Assert
		this.mockMvc.perform(patch("/documents/{id}", DOCUMENT_ID)
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().is(422))
				.andExpect(jsonPath("$.status").value(422))
				.andExpect(jsonPath("$.detail").value(
						"license_category solo aplica a la licencia de conducción"));

		verify(this.correctDocument).correct(expectedCommand);
	}

}
