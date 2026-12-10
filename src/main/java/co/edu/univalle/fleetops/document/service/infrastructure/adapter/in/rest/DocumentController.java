package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import tools.jackson.databind.JsonNode;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import co.edu.univalle.fleetops.document.service.application.port.in.DocumentView;
import co.edu.univalle.fleetops.document.service.application.port.in.ComplianceUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.ComplianceView;
import co.edu.univalle.fleetops.document.service.application.port.in.ComplianceParameterException;
import co.edu.univalle.fleetops.document.service.application.port.in.GetDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.RegisterDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.RenewDocumentUseCase;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentNumber;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerRef;
import co.edu.univalle.fleetops.document.service.domain.model.OwnerType;
import co.edu.univalle.fleetops.document.service.application.port.in.ListDocumentQuery;
import co.edu.univalle.fleetops.document.service.application.port.in.ListDocumentsUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.PageResult;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentStatus;
import co.edu.univalle.fleetops.document.service.domain.model.DocumentTypeCode;
import co.edu.univalle.fleetops.document.service.application.port.in.CancelDocumentUseCase;
import co.edu.univalle.fleetops.document.service.application.port.in.CorrectDocumentUseCase;

/**
 * Adaptador de entrada REST de documentos (DAS sec. 7).
 *
 * <p>Las anotaciones de OpenAPI ({@code @Operation}, {@code @ApiResponse}, {@code @Parameter}) generan la
 * documentación de Swagger UI. Los parámetros de consulta llegan como texto para responder 400 con los mensajes de las
 * historias de usuario; por eso cada uno declara su tipo real con {@code @Parameter}. Los ejemplos están en
 * {@link OpenApiExamples}.
 */
@RestController
@RequestMapping("/documents")
public class DocumentController {

	private static final Logger log = LoggerFactory.getLogger(DocumentController.class);

	private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

	private static final String PROBLEM = MediaType.APPLICATION_PROBLEM_JSON_VALUE;

	private static final String ID_DESCRIPTION = "Identificador del documento (UUID).";

	private static final String ID_EXAMPLE = "019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f";

	private final RegisterDocumentUseCase registerDocument;
	private final GetDocumentUseCase getDocument;
	private final ComplianceUseCase compliance;
	private final ListDocumentsUseCase listDocuments;
	private final CancelDocumentUseCase cancelDocument;
	private final CorrectDocumentUseCase correctDocument;
	private final RenewDocumentUseCase renewDocument;

	public DocumentController(
			RegisterDocumentUseCase registerDocument,
			GetDocumentUseCase getDocument,
			ComplianceUseCase compliance,
			ListDocumentsUseCase listDocuments,
			CancelDocumentUseCase cancelDocument,
			CorrectDocumentUseCase correctDocument,
			RenewDocumentUseCase renewDocument) {

		this.registerDocument = registerDocument;
		this.getDocument = getDocument;
		this.compliance = compliance;
		this.listDocuments = listDocuments;
		this.cancelDocument = cancelDocument;
		this.correctDocument = correctDocument;
		this.renewDocument = renewDocument;
	}

	@Operation(operationId = "getCompliance", tags = OpenApiTags.MANAGEMENT,
			summary = "Consultar el cumplimiento documental de un vehículo o conductor",
			description = """
					Indica si el propietario tiene toda su documentación obligatoria vigente (HU-DOC-09). Es de solo \
					lectura: no modifica datos ni publica eventos.

					- **Vehículo:** cumple si tiene SOAT y TECHNICAL_INSPECTION en VALID o EXPIRING_SOON, y \
					PROPERTY_CARD en VALID.
					- **Conductor:** cumple si su DRIVER_LICENSE está en VALID o EXPIRING_SOON.

					`missing_documents` lista los tipos obligatorios sin un documento vigente, ya sea porque no se \
					registraron o porque están vencidos. El estado se calcula con la fecha actual (America/Bogota).

					Responde 404 si el propietario no está en la réplica local. Un propietario dado de baja que sigue \
					en la réplica responde 200 con `compliant` en false.""")
	@ApiResponse(responseCode = "200", description = "Resultado de la evaluación.",
			content = @Content(mediaType = JSON, schema = @Schema(implementation = ComplianceResponse.class),
					examples = {
						@ExampleObject(name = "cumple", summary = "Vehículo con toda su documentación vigente",
								value = OpenApiExamples.COMPLIANCE_COMPLIANT),
						@ExampleObject(name = "no_cumple", summary = "Vehículo sin documentos vigentes",
								value = OpenApiExamples.COMPLIANCE_MISSING) }))
	@ApiResponse(responseCode = "400",
			description = "Falta owner_type u owner_id, o alguno tiene un formato inválido.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "parametros",
						value = OpenApiExamples.ERROR_COMPLIANCE_PARAMETERS)))
	@ApiResponse(responseCode = "404", description = "El propietario no existe en la réplica local.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "no_existe", value = OpenApiExamples.ERROR_OWNER_NOT_FOUND)))
	@GetMapping("/compliance")
	public ComplianceResponse compliance(
			@Parameter(description = "Tipo de propietario.", required = true,
					schema = @Schema(implementation = OwnerType.class), example = "VEHICLE")
			@RequestParam(name = "owner_type", required = false) String ownerType,
			@Parameter(description = "Vehículo o conductor. Debe existir en la réplica local.", required = true,
					schema = @Schema(type = "string", format = "uuid"),
					example = "01960000-0000-7000-8000-000000000001")
			@RequestParam(name = "owner_id", required = false) String ownerId) {
		OwnerType parsedOwnerType;
		UUID parsedOwnerId;
		try {
			if (ownerType == null || ownerId == null) {
				throw new ComplianceParameterException();
			}
			parsedOwnerType = OwnerType.valueOf(ownerType);
			parsedOwnerId = UUID.fromString(ownerId);
		}
		catch (IllegalArgumentException ex) {
			throw new ComplianceParameterException();
		}
		ComplianceView view = this.compliance.evaluate(new OwnerRef(parsedOwnerType, parsedOwnerId));
		List<ComplianceResponse.ComplianceDocumentResponse> documents = view.documents().stream()
				.map(document -> new ComplianceResponse.ComplianceDocumentResponse(document.documentId(),
						document.documentType(), document.status(), document.expirationDate(),
						document.daysRemaining()))
				.toList();
		return new ComplianceResponse(view.ownerType(), view.ownerId(), view.evaluatedOn(), view.compliant(),
				documents, view.missingDocuments());
	}

	/**
	 * Registra un SOAT, una revisión tecnomecánica o una tarjeta de propiedad de un vehículo, o la licencia de un
	 * conductor (HU-DOC-01 y HU-DOC-02). Responde 201 con Location.
	 */
	@Operation(operationId = "registerDocument", tags = OpenApiTags.DOCUMENTS,
			summary = "Registrar un documento",
			description = """
					Registra el SOAT, la revisión tecnomecánica o la tarjeta de propiedad de un vehículo, o la \
					licencia de conducción de un conductor (HU-DOC-01 y HU-DOC-02).

					- El estado se calcula con la fecha actual: un documento que ya venció nace `EXPIRED`.
					- Un propietario tiene como máximo **un documento activo por tipo** (`VALID`, `EXPIRING_SOON` o \
					`EXPIRED`). Para cambiarlo, use la renovación.
					- El propietario debe existir y estar activo en la réplica local.
					- En la misma transacción se guardan el documento, su auditoría y los eventos \
					`document_registered_event` y, si nace vencido, `document_expired_event`.
					- Si no nace vencido y el propietario tiene uno anulado de ese tipo que ya venció, también se \
					guarda `document_renewed_event`, para que Vehículos o Conductores levanten el bloqueo.

					Elija un ejemplo en la lista **Examples**: hay uno por tipo de documento. Cambie `document_number` \
					para repetir la prueba.""",
			requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
					content = @Content(mediaType = JSON,
						schema = @Schema(implementation = RegisterDocumentRequest.class),
							examples = {
								@ExampleObject(name = "1_soat", summary = "SOAT de un vehículo",
										value = OpenApiExamples.REGISTER_SOAT),
								@ExampleObject(name = "2_tecnomecanica",
									summary = "Revisión tecnomecánica de un vehículo",
										value = OpenApiExamples.REGISTER_TECHNICAL_INSPECTION),
								@ExampleObject(name = "3_tarjeta_de_propiedad",
										summary = "Tarjeta de propiedad (no vence: sin expiration_date)",
										value = OpenApiExamples.REGISTER_PROPERTY_CARD),
								@ExampleObject(name = "4_licencia",
									summary = "Licencia de un conductor, con su categoría",
										value = OpenApiExamples.REGISTER_DRIVER_LICENSE) })))
	@ApiResponse(responseCode = "201", description = "Documento registrado.",
			headers = @Header(name = "Location", description = "Ruta del documento creado.",
					schema = @Schema(type = "string", example = "/documents/" + ID_EXAMPLE)),
			content = @Content(mediaType = JSON, schema = @Schema(implementation = DocumentResponse.class),
					examples = {
						@ExampleObject(name = "1_soat", value = OpenApiExamples.DOCUMENT_SOAT),
						@ExampleObject(name = "2_tarjeta_de_propiedad", value = OpenApiExamples.DOCUMENT_PROPERTY_CARD),
						@ExampleObject(name = "3_licencia", value = OpenApiExamples.DOCUMENT_DRIVER_LICENSE),
						@ExampleObject(name = "4_nace_vencido", summary = "Documento que ya venció al registrarlo",
								value = OpenApiExamples.DOCUMENT_EXPIRED) }))
	@ApiResponse(responseCode = "400", description = "JSON mal formado, o una fecha o un UUID con formato inválido.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "json_roto", value = OpenApiExamples.ERROR_MALFORMED_JSON)))
	@ApiResponse(responseCode = "409",
			description = "Ya existe un documento no anulado con ese tipo y número, o el propietario ya tiene un "
					+ "documento activo de ese tipo (incluso vencido): hay que renovarlo.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = {
						@ExampleObject(name = "numero_repetido", value = OpenApiExamples.ERROR_DUPLICATE_NUMBER),
						@ExampleObject(name = "vehiculo_con_documento_activo",
								value = OpenApiExamples.ERROR_ACTIVE_DOCUMENT_EXISTS),
						@ExampleObject(name = "conductor_con_licencia_activa",
								value = OpenApiExamples.ERROR_ACTIVE_LICENSE_EXISTS) }))
	@ApiResponse(responseCode = "422",
			description = "Un campo falta o tiene un formato inválido (con `detalles`), o se incumple una regla de "
					+ "negocio: el tipo no corresponde al propietario, el propietario no existe o está dado de baja, "
					+ "expiration_date o license_category ausentes o no permitidas para el tipo.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = {
						@ExampleObject(name = "campos_invalidos", value = OpenApiExamples.ERROR_INVALID_FIELDS),
						@ExampleObject(name = "vencimiento_obligatorio",
								value = OpenApiExamples.ERROR_EXPIRATION_REQUIRED),
						@ExampleObject(name = "tipo_no_corresponde",
								value = OpenApiExamples.ERROR_TYPE_OWNER_MISMATCH),
						@ExampleObject(name = "propietario_inactivo",
							value = OpenApiExamples.ERROR_OWNER_NOT_ACTIVE) }))
	@PostMapping
	public ResponseEntity<DocumentResponse> register(@Valid @RequestBody RegisterDocumentRequest request) {
		DocumentView view = this.registerDocument.register(DocumentRestMapper.toCommand(request));
		log.info("Documento registrado document_id={} document_type={} owner_type={} document_number={} status={}",
				view.documentId(), view.documentType(), view.ownerType(),
				new DocumentNumber(view.documentNumber()).masked(), view.status());
		return ResponseEntity.created(URI.create("/documents/" + view.documentId()))
				.body(DocumentRestMapper.toResponse(view));
	}

	/**
	 * Renueva un documento conservando el anterior como historial (HU-DOC-05). Responde 201 con Location del
	 * documento nuevo. El id se declara como UUID antes del cuerpo para que un id inválido responda 400 aunque el
	 * cuerpo tampoco sea válido.
	 */
	@Operation(operationId = "renewDocument", tags = OpenApiTags.DOCUMENTS,
			summary = "Renovar un documento",
			description = """
					Reemplaza un documento por uno nuevo y conserva el anterior como historial (HU-DOC-05). `{id}` es \
					el documento que se reemplaza.

					En una sola transacción se crea el documento nuevo (enlazado en `previous_document_id`), el \
					anterior pasa a `REPLACED` y se guarda `document_renewed_event`. De dos renovaciones simultáneas \
					del mismo documento solo una tiene éxito.

					- Se puede renovar un documento `VALID`, `EXPIRING_SOON` o `EXPIRED`.
					- **No aplica a PROPERTY_CARD**: no vence.
					- El tipo y el propietario se heredan del documento anterior; si se envían, se ignoran.
					- La nueva `expiration_date` debe ser posterior a la del documento anterior y futura.""",
			requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
					content = @Content(mediaType = JSON, schema = @Schema(implementation = RenewDocumentRequest.class),
							examples = {
								@ExampleObject(name = "1_vehiculo", summary = "Renovar un SOAT o una tecnomecánica",
										value = OpenApiExamples.RENEW_REQUEST),
								@ExampleObject(name = "2_licencia", summary = "Renovar una licencia, con su categoría",
										value = OpenApiExamples.RENEW_LICENSE_REQUEST) })))
	@ApiResponse(responseCode = "201", description = "Renovación registrada: devuelve el documento nuevo.",
			headers = @Header(name = "Location", description = "Ruta del documento nuevo.",
					schema = @Schema(type = "string", example = "/documents/019a3b10-2c4d-7e5f-8a6b-7c8d9e0f1a2b")),
			content = @Content(mediaType = JSON, schema = @Schema(implementation = DocumentResponse.class),
					examples = @ExampleObject(name = "renovado", value = OpenApiExamples.DOCUMENT_RENEWED)))
	@ApiResponse(responseCode = "400", description = "El id no es un UUID, o el JSON está mal formado.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "id_invalido", value = OpenApiExamples.ERROR_INVALID_ID)))
	@ApiResponse(responseCode = "404", description = "El documento que se renueva no existe.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "no_existe", value = OpenApiExamples.ERROR_NOT_FOUND)))
	@ApiResponse(responseCode = "409",
			description = "El número ya existe para ese tipo en un documento no anulado (incluye el reintento de una "
					+ "renovación ya hecha), o el documento está `REPLACED` o `CANCELLED`.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = {
						@ExampleObject(name = "numero_repetido", value = OpenApiExamples.ERROR_RENEW_DUPLICATE_NUMBER),
						@ExampleObject(name = "estado_no_renovable",
								value = OpenApiExamples.ERROR_RENEW_NOT_RENEWABLE_STATE) }))
	@ApiResponse(responseCode = "422",
			description = "La tarjeta de propiedad no se renueva, las fechas no cumplen las reglas, o un campo falta o "
					+ "tiene un formato inválido (con `detalles`).",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = {
						@ExampleObject(name = "tarjeta_no_se_renueva",
							value = OpenApiExamples.ERROR_RENEW_PROPERTY_CARD),
						@ExampleObject(name = "vencimiento_no_posterior",
								value = OpenApiExamples.ERROR_RENEW_EXPIRATION_NOT_AFTER),
						@ExampleObject(name = "vencimiento_no_futuro",
								value = OpenApiExamples.ERROR_RENEW_EXPIRATION_NOT_FUTURE),
						@ExampleObject(name = "numero_invalido", value = OpenApiExamples.ERROR_RENEW_INVALID_NUMBER) }))
	@PostMapping("/{id}/renewals")
	public ResponseEntity<DocumentResponse> renew(
			@Parameter(description = "Documento que se reemplaza (UUID).", example = ID_EXAMPLE)
			@PathVariable("id") UUID documentId,
			@Valid @RequestBody RenewDocumentRequest request) {
		DocumentView view = this.renewDocument.renew(DocumentRestMapper.toCommand(documentId, request));
		log.info("Documento renovado document_id={} previous_document_id={} document_type={} document_number={} "
				+ "status={}", view.documentId(), view.previousDocumentId(), view.documentType(),
				new DocumentNumber(view.documentNumber()).masked(), view.status());
		return ResponseEntity.created(URI.create("/documents/" + view.documentId()))
				.body(DocumentRestMapper.toResponse(view));
	}

	/**
	 * HU-DOC-03. Consulta un documento por su identificador.
	 * @param documentId identificador del documento
	 * @return información del documento con su vigencia actual
	 */
	@Operation(operationId = "getDocument", tags = OpenApiTags.DOCUMENTS,
			summary = "Consultar un documento",
			description = """
					Devuelve un documento por su identificador (HU-DOC-03). `status` y `days_remaining` se recalculan \
					con la fecha actual en cada consulta: no dependen de que el job diario ya haya corrido.

					También devuelve los documentos `REPLACED` y `CANCELLED`, que quedan como historial.""")
	@ApiResponse(responseCode = "200", description = "El documento.",
			content = @Content(mediaType = JSON, schema = @Schema(implementation = DocumentResponse.class),
					examples = {
						@ExampleObject(name = "1_vigente", value = OpenApiExamples.DOCUMENT_SOAT),
						@ExampleObject(name = "2_sin_vencimiento", value = OpenApiExamples.DOCUMENT_PROPERTY_CARD),
						@ExampleObject(name = "3_anulado", value = OpenApiExamples.DOCUMENT_CANCELLED) }))
	@ApiResponse(responseCode = "400", description = "El id no es un UUID.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "id_invalido", value = OpenApiExamples.ERROR_INVALID_ID)))
	@ApiResponse(responseCode = "404", description = "El documento no existe.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "no_existe", value = OpenApiExamples.ERROR_NOT_FOUND)))
	@GetMapping("/{id}")
	public ResponseEntity<DocumentResponse> getById(
			@Parameter(description = ID_DESCRIPTION, schema = @Schema(type = "string", format = "uuid"),
					example = ID_EXAMPLE)
			@PathVariable("id") String documentId) {

		UUID id = QueryParameters.parseUuid(
				documentId, "El identificador debe ser un UUID válido");

		DocumentView view = this.getDocument.getById(id);

		return ResponseEntity.ok(
				DocumentRestMapper.toResponse(view));
	}

	/**
	 * Anula un documento registrado por error (HU-DOC-04).
	 * @param documentId identificador recibido en la ruta
	 * @param request cuerpo de la petición de anulación
	 * @return documento anulado
	 */
	@Operation(operationId = "cancelDocument", tags = OpenApiTags.DOCUMENTS,
			summary = "Anular un documento",
			description = """
					Anula un documento que se registró por error (HU-DOC-04). Es una anulación lógica: el documento \
					pasa a `CANCELLED` con su motivo y la fecha, y nunca se borra.

					- Solo se puede anular un documento `VALID`, `EXPIRING_SOON` o `EXPIRED`. Aplica también a \
					PROPERTY_CARD.
					- Un documento anulado libera su `document_number`: se puede registrar de nuevo, por \
					ejemplo con el propietario correcto.
					- La anulación **no publica ningún evento**: si el documento estaba vencido, Vehículos o \
					Conductores mantienen el bloqueo hasta que se registre otro del mismo tipo que no esté \
					vencido.""",
			requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
					content = @Content(mediaType = JSON, schema = @Schema(implementation = CancelDocumentRequest.class),
							examples = @ExampleObject(name = "motivo", value = OpenApiExamples.CANCEL_REQUEST))))
	@ApiResponse(responseCode = "200", description = "Documento anulado.",
			content = @Content(mediaType = JSON, schema = @Schema(implementation = DocumentResponse.class),
					examples = @ExampleObject(name = "anulado", value = OpenApiExamples.DOCUMENT_CANCELLED)))
	@ApiResponse(responseCode = "400", description = "El id no es un UUID, o el JSON está mal formado.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "id_invalido", value = OpenApiExamples.ERROR_INVALID_ID)))
	@ApiResponse(responseCode = "404", description = "El documento no existe.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "no_existe", value = OpenApiExamples.ERROR_NOT_FOUND)))
	@ApiResponse(responseCode = "409", description = "El documento ya está `CANCELLED` o `REPLACED`.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "estado_final", value = OpenApiExamples.ERROR_FINAL_STATE)))
	@ApiResponse(responseCode = "422", description = "El motivo falta o no tiene entre 10 y 200 caracteres.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "motivo_invalido",
						value = OpenApiExamples.ERROR_CANCELLATION_REASON)))
	@PostMapping("/{id}/cancellation")
	public ResponseEntity<DocumentResponse> cancel(
			@Parameter(description = ID_DESCRIPTION, schema = @Schema(type = "string", format = "uuid"),
					example = ID_EXAMPLE)
			@PathVariable("id") String documentId,
			@RequestBody(required = false) CancelDocumentRequest request) {

		UUID id = QueryParameters.parseUuid(documentId,
				"El identificador debe ser un UUID válido");

		DocumentView view = this.cancelDocument.cancel(
				DocumentRestMapper.toCommand(id, request));

		return ResponseEntity.ok(DocumentRestMapper.toResponse(view));
	}

	/**
	 * Corrige los datos de un documento existente (HU-DOC-04).
	 * @param documentId identificador recibido en la ruta
	 * @param request cuerpo de la petición de corrección
	 * @return documento corregido con su vigencia actual
	 */
	@Operation(operationId = "correctDocument", tags = OpenApiTags.DOCUMENTS,
			summary = "Corregir un documento",
			description = """
					Corrige los datos de un documento registrado con errores (HU-DOC-04). Es una actualización \
					parcial: envíe solo los campos que cambian, al menos uno. Un campo ausente no se toca.

					- Solo se corrige un documento activo (`VALID`, `EXPIRING_SOON` o `EXPIRED`).
					- Se recalculan el estado y los días restantes. Si cambia `expiration_date`, se reinician las \
					alertas ya emitidas.
					- Corregir un documento `EXPIRED` a una fecha futura lo deja vigente y publica \
					`document_renewed_event` (origen CORRECTION); si la corrección lo deja vencido, publica \
					`document_expired_event`.
					- **No se pueden modificar** `document_type`, `owner_type`, `owner_id` ni `status`: enviarlos \
					responde 422. Para cambiar de documento, use la renovación.
					- Los campos obligatorios no se pueden limpiar con `null`.""",
			requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
					content = @Content(mediaType = JSON,
						schema = @Schema(implementation = CorrectDocumentRequest.class),
							examples = {
								@ExampleObject(name = "entidad", summary = "Corregir la entidad que lo expidió",
										value = OpenApiExamples.CORRECT_ISSUING_ENTITY),
								@ExampleObject(name = "vencimiento", summary = "Corregir la fecha de vencimiento",
										value = OpenApiExamples.CORRECT_EXPIRATION_DATE) })))
	@ApiResponse(responseCode = "200", description = "Documento corregido, con su estado recalculado.",
			content = @Content(mediaType = JSON, schema = @Schema(implementation = DocumentResponse.class),
					examples = @ExampleObject(name = "corregido", value = OpenApiExamples.DOCUMENT_CORRECTED)))
	@ApiResponse(responseCode = "400", description = "El id no es un UUID, o el JSON está mal formado.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "id_invalido", value = OpenApiExamples.ERROR_INVALID_ID)))
	@ApiResponse(responseCode = "404", description = "El documento no existe.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "no_existe", value = OpenApiExamples.ERROR_NOT_FOUND)))
	@ApiResponse(responseCode = "409",
			description = "El documento está `REPLACED` o `CANCELLED` (estados finales), o el nuevo número ya existe "
					+ "para ese tipo en un documento no anulado.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = @ExampleObject(name = "estado_final", value = OpenApiExamples.ERROR_FINAL_STATE)))
	@ApiResponse(responseCode = "422",
			description = "Cuerpo vacío, campo que no se puede modificar o desconocido, valor con formato inválido, o "
					+ "una regla del tipo (por ejemplo, expiration_date en PROPERTY_CARD).",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = {
						@ExampleObject(name = "cuerpo_vacio", value = OpenApiExamples.ERROR_CORRECTION_EMPTY),
						@ExampleObject(name = "campo_no_modificable",
								value = OpenApiExamples.ERROR_CORRECTION_IMMUTABLE),
						@ExampleObject(name = "fecha_mal_formada",
							value = OpenApiExamples.ERROR_CORRECTION_BAD_DATE) }))
	@PatchMapping("/{id}")
	public ResponseEntity<DocumentResponse> correct(
			@Parameter(description = ID_DESCRIPTION, schema = @Schema(type = "string", format = "uuid"),
					example = ID_EXAMPLE)
			@PathVariable("id") String documentId,
			@RequestBody(required = false) JsonNode request) {

		UUID id = QueryParameters.parseUuid(documentId,
				"El identificador debe ser un UUID válido");

		DocumentView view = this.correctDocument.correct(
				DocumentCorrectionRequestMapper.toCommand(id, request));

		return ResponseEntity.ok(DocumentRestMapper.toResponse(view));
	}

	/**
	 * HU-DOC-03. Listado de documentos con filtros y paginación.
	 */
	@Operation(operationId = "listDocuments", tags = OpenApiTags.DOCUMENTS,
			summary = "Listar documentos",
			description = """
					Lista documentos con filtros combinables y paginación (HU-DOC-03). Todos los filtros son \
					opcionales.

					- Orden: por `expiration_date` ascendente; los que no vencen (PROPERTY_CARD) van al final.
					- Sin filtro de estado, **no** incluye los `CANCELLED`: pídalos con `status=CANCELLED`.
					- `VALID`, `EXPIRING_SOON` y `EXPIRED` se evalúan con la fecha actual, no con el estado guardado.
					- `owner_id` exige `owner_type`.
					- `expiration_date_from` y `expiration_date_to` filtran por rango de vencimiento, inclusivo; se \
					pueden usar por separado. Los documentos que no vencen no aparecen si se usa alguno.""")
	@ApiResponse(responseCode = "200", description = "Página de documentos; `content` vacío si no hay resultados.",
			content = @Content(mediaType = JSON, schema = @Schema(implementation = DocumentPageResponse.class),
					examples = {
						@ExampleObject(name = "con_resultados", value = OpenApiExamples.DOCUMENT_PAGE),
						@ExampleObject(name = "sin_resultados", value = OpenApiExamples.DOCUMENT_PAGE_EMPTY) }))
	@ApiResponse(responseCode = "400",
			description = "Un filtro fuera del catálogo o con formato inválido (incluidos owner_id y las fechas), "
					+ "`size` fuera de 1 a 100, `page` negativo, `owner_id` sin `owner_type`, o "
					+ "`expiration_date_from` posterior a `expiration_date_to`.",
			content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailsResponse.class),
					examples = {
						@ExampleObject(name = "filtro_invalido", value = OpenApiExamples.ERROR_INVALID_FILTER),
						@ExampleObject(name = "size_invalido", value = OpenApiExamples.ERROR_INVALID_SIZE) }))
	@GetMapping
	public ResponseEntity<PageResult<DocumentResponse>> listDocuments(
			@Parameter(description = "Tipo de propietario. Obligatorio si se envía owner_id.",
					schema = @Schema(implementation = OwnerType.class))
			@RequestParam(name = "owner_type", required = false) String ownerType,
			@Parameter(description = "Vehículo o conductor.", schema = @Schema(type = "string", format = "uuid"),
					example = "01960000-0000-7000-8000-000000000001")
			@RequestParam(name = "owner_id", required = false) String ownerId,
			@Parameter(description = "Tipo de documento.", schema = @Schema(implementation = DocumentTypeCode.class))
			@RequestParam(name = "document_type", required = false) String documentType,
			@Parameter(description = "Estado. Por defecto se excluyen los CANCELLED.",
					schema = @Schema(implementation = DocumentStatus.class))
			@RequestParam(name = "status", required = false) String status,
			@Parameter(description = "Vence en esta fecha o después (YYYY-MM-DD).",
					schema = @Schema(type = "string", format = "date"), example = "2027-01-01")
			@RequestParam(name = "expiration_date_from", required = false) String expirationDateFrom,
			@Parameter(description = "Vence en esta fecha o antes (YYYY-MM-DD). No puede ser anterior a "
					+ "expiration_date_from.", schema = @Schema(type = "string", format = "date"),
					example = "2027-12-31")
			@RequestParam(name = "expiration_date_to", required = false) String expirationDateTo,
			@Parameter(description = "Número de página, desde 0.",
					schema = @Schema(type = "integer", minimum = "0", defaultValue = "0"))
			@RequestParam(name = "page", required = false) String page,
			@Parameter(description = "Elementos por página, de 1 a 100.",
					schema = @Schema(type = "integer", minimum = "1", maximum = "100", defaultValue = "20"))
			@RequestParam(name = "size", required = false) String size) {

		ListDocumentQuery query = new ListDocumentQuery(
				QueryParameters.toEnum(ownerType, OwnerType.class, "owner_type"),
				QueryParameters.toUuid(ownerId, "owner_id"),
				QueryParameters.toEnum(documentType, DocumentTypeCode.class, "document_type"),
				QueryParameters.toEnum(status, DocumentStatus.class, "status"),
				QueryParameters.toDate(expirationDateFrom, "expiration_date_from"),
				QueryParameters.toDate(expirationDateTo, "expiration_date_to"),
				QueryParameters.toPageQuery(page, size));

		PageResult<DocumentResponse> response = this.listDocuments
				.listDocuments(query)
				.map(DocumentRestMapper::toResponse);

		return ResponseEntity.ok(response);
	}

}
