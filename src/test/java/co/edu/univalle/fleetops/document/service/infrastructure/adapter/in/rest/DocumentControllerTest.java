package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import co.edu.univalle.fleetops.document.service.infrastructure.config.SecurityConfiguration;
import co.edu.univalle.fleetops.document.service.application.port.in.DocumentView;
import co.edu.univalle.fleetops.document.service.application.port.in.ComplianceUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.ComplianceView;
import co.edu.univalle.fleetops.document.service.application.port.in.RegisterDocumentCommand;
import co.edu.univalle.fleetops.document.service.application.port.in.RegisterDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.GetDocumentUseCase;
import co.edu.univalle.fleetops.document.service.domain.exception.ResourceNotFoundException;
import co.edu.univalle.fleetops.document.service.domain.exception.BusinessRuleViolationException;
import co.edu.univalle.fleetops.document.service.domain.exception.DomainConflictException;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentStatus;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;
import co.edu.univalle.fleetops.document.service.application.port.in.ListDocumentsUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.CancelDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.CorrectDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.RenewDocumentUseCase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DocumentController.class)
@Import(SecurityConfiguration.class)
@ActiveProfiles("test")
class DocumentControllerTest {

	private static final UUID DOCUMENT_ID = UUID.fromString("019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f");

	private static final UUID VEHICLE_ID = UUID.fromString("01960000-0000-7000-8000-000000000001");

	private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

	private static final String SOAT_REQUEST = """
			{ "document_type": "SOAT", "owner_type": "VEHICLE",
			  "owner_id": "01960000-0000-7000-8000-000000000001",
			  "document_number": "AT-1300-0045-2026", "issuing_entity": "Seguros Demo S.A.",
			  "issue_date": "2026-10-01", "expiration_date": "2027-09-30" }
			""";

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

	@Test
	void should_respond_201_with_location_snake_case_body_and_correlation_id() throws Exception {
		// Arrange
		given(this.registerDocument.register(any())).willReturn(soatView());

		// Act + Assert
		this.mockMvc.perform(post("/documents").contentType(MediaType.APPLICATION_JSON).content(SOAT_REQUEST))
			.andExpect(status().isCreated())
			.andExpect(header().string("Location", "/documents/" + DOCUMENT_ID))
			.andExpect(header().string("X-Correlation-Id", matchesPattern(UUID_PATTERN)))
			.andExpect(jsonPath("$.document_id").value(DOCUMENT_ID.toString()))
			.andExpect(jsonPath("$.document_type").value("SOAT"))
			.andExpect(jsonPath("$.owner_type").value("VEHICLE"))
			.andExpect(jsonPath("$.document_number").value("AT-1300-0045-2026"))
			.andExpect(jsonPath("$.issue_date").value("2026-10-01"))
			.andExpect(jsonPath("$.expiration_date").value("2027-09-30"))
			.andExpect(jsonPath("$.license_category").value(nullValue()))
			.andExpect(jsonPath("$.status").value("VALID"))
			.andExpect(jsonPath("$.days_remaining").value(339))
			.andExpect(jsonPath("$.previous_document_id").value(nullValue()))
			.andExpect(jsonPath("$.cancellation_reason").value(nullValue()))
			.andExpect(jsonPath("$.cancelled_at").value(nullValue()))
			// Marcas de tiempo con el desfase de Bogotá (DAS sec. 7, decisión P-02 del 08-11-2026)
			.andExpect(jsonPath("$.created_at").value("2026-10-26T10:04:05-05:00"))
			.andExpect(jsonPath("$.updated_at").value("2026-10-26T10:04:05-05:00"));
	}

	@Test
	void should_map_the_request_to_the_register_command() throws Exception {
		// Arrange
		given(this.registerDocument.register(any())).willReturn(soatView());

		// Act
		this.mockMvc.perform(post("/documents").contentType(MediaType.APPLICATION_JSON).content(SOAT_REQUEST));

		// Assert
		ArgumentCaptor<RegisterDocumentCommand> command = ArgumentCaptor.forClass(RegisterDocumentCommand.class);
		verify(this.registerDocument).register(command.capture());
		assertThat(command.getValue()).isEqualTo(new RegisterDocumentCommand(DocumentTypeCode.SOAT,
				OwnerType.VEHICLE, VEHICLE_ID, "AT-1300-0045-2026", "Seguros Demo S.A.", LocalDate.of(2026, 10, 1),
				LocalDate.of(2027, 9, 30), null));
	}

	@Test
	void should_reuse_a_valid_correlation_id_sent_by_the_client() throws Exception {
		// Arrange
		given(this.registerDocument.register(any())).willReturn(soatView());
		String correlationId = "6f1c2b7e-3d4a-4b5c-9d6e-7f8a9b0c1d2e";

		// Act + Assert
		this.mockMvc
			.perform(post("/documents").header("X-Correlation-Id", correlationId)
				.contentType(MediaType.APPLICATION_JSON)
				.content(SOAT_REQUEST))
			.andExpect(header().string("X-Correlation-Id", correlationId));
	}

	@Test
	void should_respond_422_with_snake_case_field_details_when_required_fields_are_missing() throws Exception {
		// Act + Assert
		this.mockMvc
			.perform(post("/documents").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "owner_type": "BOAT", "owner_id": "01960000-0000-7000-8000-000000000001",
						  "document_number": "AT-1", "issuing_entity": "Seguros Demo S.A." }
						"""))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.title").value("Datos inválidos"))
			.andExpect(jsonPath("$.detalles[*].campo").value(hasItems("document_type", "owner_type", "issue_date")));
		verifyNoInteractions(this.registerDocument);
	}

	@Test
	void should_respond_400_when_the_json_is_malformed() throws Exception {
		this.mockMvc
			.perform(post("/documents").contentType(MediaType.APPLICATION_JSON).content("{ \"document_type\": "))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.title").value("Solicitud mal formada"));
	}

	@Test
	void should_respond_400_when_a_date_has_an_invalid_format() throws Exception {
		this.mockMvc
			.perform(post("/documents").contentType(MediaType.APPLICATION_JSON)
				.content(SOAT_REQUEST.replace("2027-09-30", "2027-13-45")))
			.andExpect(status().isBadRequest());
		verifyNoInteractions(this.registerDocument);
	}

	@Test
	void should_respond_400_when_the_owner_id_is_not_a_uuid() throws Exception {
		this.mockMvc
			.perform(post("/documents").contentType(MediaType.APPLICATION_JSON)
				.content(SOAT_REQUEST.replace("01960000-0000-7000-8000-000000000001", "not-a-uuid")))
			.andExpect(status().isBadRequest());
	}

	@Test
	void should_respond_409_when_the_use_case_reports_a_conflict() throws Exception {
		// Arrange
		given(this.registerDocument.register(any()))
			.willThrow(new DomainConflictException("Ya existe un documento SOAT no anulado con ese document_number"));

		// Act + Assert
		this.mockMvc.perform(post("/documents").contentType(MediaType.APPLICATION_JSON).content(SOAT_REQUEST))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail").value("Ya existe un documento SOAT no anulado con ese document_number"));
	}

	@Test
	void should_respond_422_when_the_use_case_reports_a_business_rule_violation() throws Exception {
		// Arrange
		given(this.registerDocument.register(any()))
			.willThrow(new BusinessRuleViolationException("expiration_date es obligatoria para el tipo SOAT"));

		// Act + Assert
		this.mockMvc.perform(post("/documents").contentType(MediaType.APPLICATION_JSON).content(SOAT_REQUEST))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.detail").value("expiration_date es obligatoria para el tipo SOAT"));
	}

	@Test
	void should_respond_200_when_document_exists() throws Exception {
		// Arrange
		given(this.getDocument.getById(DOCUMENT_ID))
				.willReturn(soatView());

		// Act + Assert
		this.mockMvc.perform(get("/documents/{id}", DOCUMENT_ID))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.document_id")
						.value(DOCUMENT_ID.toString()))
				.andExpect(jsonPath("$.document_type").value("SOAT"))
				.andExpect(jsonPath("$.owner_type").value("VEHICLE"))
				.andExpect(jsonPath("$.status").value("VALID"))
				.andExpect(jsonPath("$.days_remaining").value(339));

		verify(this.getDocument).getById(DOCUMENT_ID);
	}

	@Test
	void should_respond_404_when_document_does_not_exist() throws Exception {
		// Arrange
		given(this.getDocument.getById(DOCUMENT_ID))
				.willThrow(new ResourceNotFoundException(
						"Documento no encontrado"));

		// Act + Assert
		this.mockMvc.perform(get("/documents/{id}", DOCUMENT_ID))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.title")
						.value("Recurso no encontrado"))
				.andExpect(jsonPath("$.detail")
						.value("Documento no encontrado"));

		verify(this.getDocument).getById(DOCUMENT_ID);
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"uuid-invalido",
			"1-1-1-1-1",
			"550e8400-e29b-41d4-a716-44665544000",
			"550e8400-e29b-41d4-a716-44665544000g"
	})
	void should_respond_400_when_document_id_is_not_a_uuid(
			String documentId) throws Exception {

		this.mockMvc.perform(get("/documents/{id}", documentId))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail")
						.value("El identificador debe ser un UUID válido"));

		verifyNoInteractions(this.getDocument);
	}

	@Test
	void should_evaluate_vehicle_compliance_with_the_required_query_parameters() throws Exception {
		given(this.compliance.evaluate(any())).willReturn(new ComplianceView(
				OwnerType.VEHICLE, VEHICLE_ID, LocalDate.of(2026, 10, 26), false,
				List.of(new ComplianceView.ComplianceDocumentView(DOCUMENT_ID,
						DocumentTypeCode.SOAT, DocumentStatus.EXPIRED,
						LocalDate.of(2026, 10, 20), -6)),
				List.of(DocumentTypeCode.SOAT)));

		this.mockMvc.perform(get("/documents/compliance")
				.queryParam("owner_type", "VEHICLE")
				.queryParam("owner_id", VEHICLE_ID.toString()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.owner_type").value("VEHICLE"))
			.andExpect(jsonPath("$.owner_id").value(VEHICLE_ID.toString()))
			.andExpect(jsonPath("$.evaluated_on").value("2026-10-26"))
			.andExpect(jsonPath("$.compliant").value(false))
			.andExpect(jsonPath("$.documents[0].document_id").value(DOCUMENT_ID.toString()))
			.andExpect(jsonPath("$.documents[0].days_remaining").value(-6))
			.andExpect(jsonPath("$.missing_documents[0]").value("SOAT"));
	}

	@Test
	void should_respond_400_when_compliance_parameters_are_missing() throws Exception {
		this.mockMvc.perform(get("/documents/compliance"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail")
				.value("Los parámetros owner_type y owner_id son obligatorios y válidos"));
		verifyNoInteractions(this.compliance);
	}

	@Test
	void should_respond_400_when_compliance_parameters_are_invalid() throws Exception {
		this.mockMvc.perform(get("/documents/compliance")
				.queryParam("owner_type", "BOAT")
				.queryParam("owner_id", "not-a-uuid"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail")
				.value("Los parámetros owner_type y owner_id son obligatorios y válidos"));
		verifyNoInteractions(this.compliance);
	}

	@Test
	void should_respond_404_when_the_compliance_owner_does_not_exist() throws Exception {
		given(this.compliance.evaluate(any()))
			.willThrow(new ResourceNotFoundException("Propietario no encontrado"));

		this.mockMvc.perform(get("/documents/compliance")
				.queryParam("owner_type", "VEHICLE")
				.queryParam("owner_id", VEHICLE_ID.toString()))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.detail").value("Propietario no encontrado"));
	}

	private static DocumentView soatView() {
		Instant now = Instant.parse("2026-10-26T15:04:05Z");
		return new DocumentView(DOCUMENT_ID, DocumentTypeCode.SOAT, OwnerType.VEHICLE, VEHICLE_ID,
				"AT-1300-0045-2026", "Seguros Demo S.A.", LocalDate.of(2026, 10, 1), LocalDate.of(2027, 9, 30), null,
				DocumentStatus.VALID, 339, null, null, null, now, now);
	}

}
