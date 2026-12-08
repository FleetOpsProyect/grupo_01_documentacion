package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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
import co.edu.univalle.fleetops.document.service.application.port.in.CorrectDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.DocumentView;
import co.edu.univalle.fleetops.document.service.application.port.in.GetDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.ListDocumentsUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.RegisterDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.RenewDocumentCommand;
import co.edu.univalle.fleetops.document.service.application.port.in.RenewDocumentUseCase;
import co.edu.univalle.fleetops.document.service.domain.exception.BusinessRuleViolationException;
import co.edu.univalle.fleetops.document.service.domain.exception.DomainConflictException;
import co.edu.univalle.fleetops.document.service.domain.exception.ResourceNotFoundException;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentStatus;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItems;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Slice web de {@code POST /documents/{id}/renewals} (HU-DOC-05).
 */
@WebMvcTest(DocumentController.class)
@Import(SecurityConfiguration.class)
@ActiveProfiles("test")
class DocumentRenewalControllerTest {

	private static final UUID PREVIOUS_ID = UUID.fromString("019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f");

	private static final UUID RENEWED_ID = UUID.fromString("019a3b10-2c4d-7e5f-8a6b-7c8d9e0f1a2b");

	private static final UUID VEHICLE_ID = UUID.fromString("01960000-0000-7000-8000-000000000001");

	private static final String RENEWAL_REQUEST = """
			{ "document_number": "AT-1300-0099-2027", "issuing_entity": "Seguros Demo S.A.",
			  "issue_date": "2026-10-25", "expiration_date": "2028-09-24" }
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
	void should_respond_201_with_the_location_of_the_new_document() throws Exception {
		// Arrange
		given(this.renewDocument.renew(any())).willReturn(renewedView());

		// Act + Assert (criterio 1)
		this.mockMvc.perform(post("/documents/{id}/renewals", PREVIOUS_ID).contentType(MediaType.APPLICATION_JSON)
				.content(RENEWAL_REQUEST))
			.andExpect(status().isCreated())
			.andExpect(header().string("Location", "/documents/" + RENEWED_ID))
			.andExpect(jsonPath("$.document_id").value(RENEWED_ID.toString()))
			.andExpect(jsonPath("$.previous_document_id").value(PREVIOUS_ID.toString()))
			.andExpect(jsonPath("$.document_number").value("AT-1300-0099-2027"))
			.andExpect(jsonPath("$.expiration_date").value("2028-09-24"))
			.andExpect(jsonPath("$.status").value("VALID"))
			.andExpect(jsonPath("$.days_remaining").value(699));
	}

	@Test
	void should_ignore_the_type_and_owner_when_they_come_in_the_request() throws Exception {
		// Arrange
		given(this.renewDocument.renew(any())).willReturn(renewedView());
		String request = """
				{ "document_type": "DRIVER_LICENSE", "owner_type": "DRIVER",
				  "owner_id": "01960000-0000-7000-8000-000000000101",
				  "document_number": "AT-1300-0099-2027", "issuing_entity": "Seguros Demo S.A.",
				  "issue_date": "2026-10-25", "expiration_date": "2028-09-24" }
				""";

		// Act
		this.mockMvc.perform(post("/documents/{id}/renewals", PREVIOUS_ID).contentType(MediaType.APPLICATION_JSON)
				.content(request))
			.andExpect(status().isCreated());

		// Assert (criterio 1: el tipo y el propietario se toman del documento anterior)
		ArgumentCaptor<RenewDocumentCommand> command = ArgumentCaptor.forClass(RenewDocumentCommand.class);
		verify(this.renewDocument).renew(command.capture());
		assertThat(command.getValue()).isEqualTo(new RenewDocumentCommand(PREVIOUS_ID, "AT-1300-0099-2027",
				"Seguros Demo S.A.", LocalDate.of(2026, 10, 25), LocalDate.of(2028, 9, 24), null));
	}

	@Test
	void should_respond_400_when_the_id_is_not_a_uuid_even_if_the_body_is_invalid() throws Exception {
		// Act + Assert (criterio 2)
		this.mockMvc.perform(post("/documents/no-es-uuid/renewals").contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("El identificador debe ser un UUID válido"));
		verifyNoInteractions(this.renewDocument);
	}

	@Test
	void should_respond_404_when_the_document_does_not_exist() throws Exception {
		// Arrange
		given(this.renewDocument.renew(any())).willThrow(new ResourceNotFoundException("Documento no encontrado"));

		// Act + Assert (criterio 2)
		this.mockMvc.perform(post("/documents/{id}/renewals", PREVIOUS_ID).contentType(MediaType.APPLICATION_JSON)
				.content(RENEWAL_REQUEST))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.detail").value("Documento no encontrado"));
	}

	@Test
	void should_respond_409_when_the_number_already_exists() throws Exception {
		// Arrange
		given(this.renewDocument.renew(any()))
			.willThrow(new DomainConflictException("Ya existe un documento con ese tipo y número"));

		// Act + Assert (criterios 6 y 7)
		this.mockMvc.perform(post("/documents/{id}/renewals", PREVIOUS_ID).contentType(MediaType.APPLICATION_JSON)
				.content(RENEWAL_REQUEST))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail").value("Ya existe un documento con ese tipo y número"));
	}

	@Test
	void should_respond_422_when_the_use_case_rejects_the_renewal() throws Exception {
		// Arrange
		given(this.renewDocument.renew(any()))
			.willThrow(new BusinessRuleViolationException("La tarjeta de propiedad no se renueva"));

		// Act + Assert (criterio 4)
		this.mockMvc.perform(post("/documents/{id}/renewals", PREVIOUS_ID).contentType(MediaType.APPLICATION_JSON)
				.content(RENEWAL_REQUEST))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.detail").value("La tarjeta de propiedad no se renueva"));
	}

	@Test
	void should_respond_422_with_field_details_when_the_format_is_invalid() throws Exception {
		// Arrange: número con caracteres no permitidos, entidad muy corta y sin expiration_date
		String request = """
				{ "document_number": "AT 1#", "issuing_entity": "AB", "issue_date": "2026-10-25" }
				""";

		// Act + Assert (criterio 3: formato de HU-DOC-01, criterio 2)
		this.mockMvc.perform(post("/documents/{id}/renewals", PREVIOUS_ID).contentType(MediaType.APPLICATION_JSON)
				.content(request))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.detalles[*].campo")
				.value(hasItems("document_number", "issuing_entity", "expiration_date")));
		verifyNoInteractions(this.renewDocument);
	}

	private static DocumentView renewedView() {
		Instant now = Instant.parse("2026-10-26T17:00:00Z");
		return new DocumentView(RENEWED_ID, DocumentTypeCode.SOAT, OwnerType.VEHICLE, VEHICLE_ID,
				"AT-1300-0099-2027", "Seguros Demo S.A.", LocalDate.of(2026, 10, 25), LocalDate.of(2028, 9, 24), null,
				DocumentStatus.VALID, 699, PREVIOUS_ID, null, null, now, now);
	}

}
