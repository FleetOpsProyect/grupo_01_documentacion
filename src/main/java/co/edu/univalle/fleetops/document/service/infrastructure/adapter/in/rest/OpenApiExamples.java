package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

/**
 * Ejemplos de la documentación OpenAPI (Swagger UI). Los cuerpos de petición usan los propietarios de la semilla de
 * desarrollo ({@code database/document_seed_dev.sql}), así que «Try it out» funciona con la base recién creada.
 *
 * <p>Los mensajes de error son los que el servicio responde hoy, verificados ejecutándolo. Las diferencias con los
 * mensajes esperados por las historias de usuario están en «Brechas en el código» de
 * {@code docs/G01_Historias_Usuario.md}: al cerrar una brecha, se actualiza el ejemplo correspondiente aquí.
 */
final class OpenApiExamples {

	private OpenApiExamples() {
	}

	// -- Cuerpos de petición -----------------------------------------------------------------------------------

	static final String REGISTER_SOAT = """
			{
			  "document_type": "SOAT",
			  "owner_type": "VEHICLE",
			  "owner_id": "01960000-0000-7000-8000-000000000001",
			  "document_number": "AT-1300-0045-2026",
			  "issuing_entity": "Seguros Demo S.A.",
			  "issue_date": "2026-10-01",
			  "expiration_date": "2027-09-30"
			}""";

	static final String REGISTER_TECHNICAL_INSPECTION = """
			{
			  "document_type": "TECHNICAL_INSPECTION",
			  "owner_type": "VEHICLE",
			  "owner_id": "01960000-0000-7000-8000-000000000001",
			  "document_number": "RTM-554433",
			  "issuing_entity": "CDA Demo S.A.",
			  "issue_date": "2026-10-01",
			  "expiration_date": "2027-03-15"
			}""";

	static final String REGISTER_PROPERTY_CARD = """
			{
			  "document_type": "PROPERTY_CARD",
			  "owner_type": "VEHICLE",
			  "owner_id": "01960000-0000-7000-8000-000000000001",
			  "document_number": "TP-998877",
			  "issuing_entity": "Tránsito de Cali",
			  "issue_date": "2020-05-10"
			}""";

	static final String REGISTER_DRIVER_LICENSE = """
			{
			  "document_type": "DRIVER_LICENSE",
			  "owner_type": "DRIVER",
			  "owner_id": "01960000-0000-7000-8000-000000000101",
			  "document_number": "LIC-1020304050",
			  "issuing_entity": "Secretaría de Movilidad de Cali",
			  "issue_date": "2024-03-01",
			  "expiration_date": "2034-03-01",
			  "license_category": "C1"
			}""";

	static final String CORRECT_ISSUING_ENTITY = """
			{
			  "issuing_entity": "Seguros Demo S.A.S."
			}""";

	static final String CORRECT_EXPIRATION_DATE = """
			{
			  "expiration_date": "2027-10-15"
			}""";

	static final String CANCEL_REQUEST = """
			{
			  "reason": "Se registró con la placa de otro vehículo"
			}""";

	static final String RENEW_REQUEST = """
			{
			  "document_number": "AT-1300-0099-2027",
			  "issuing_entity": "Seguros Demo S.A.",
			  "issue_date": "2026-10-25",
			  "expiration_date": "2028-09-24"
			}""";

	static final String RENEW_LICENSE_REQUEST = """
			{
			  "document_number": "LIC-1020304099",
			  "issuing_entity": "Secretaría de Movilidad de Cali",
			  "issue_date": "2026-10-25",
			  "expiration_date": "2036-10-24",
			  "license_category": "C1"
			}""";

	// -- Documentos --------------------------------------------------------------------------------------------

	static final String DOCUMENT_SOAT = """
			{
			  "document_id": "019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f",
			  "document_type": "SOAT",
			  "owner_type": "VEHICLE",
			  "owner_id": "01960000-0000-7000-8000-000000000001",
			  "document_number": "AT-1300-0045-2026",
			  "issuing_entity": "Seguros Demo S.A.",
			  "issue_date": "2026-10-01",
			  "expiration_date": "2027-09-30",
			  "license_category": null,
			  "status": "VALID",
			  "days_remaining": 298,
			  "previous_document_id": null,
			  "cancellation_reason": null,
			  "cancelled_at": null,
			  "created_at": "2026-12-06T10:22:38.127143-05:00",
			  "updated_at": "2026-12-06T10:22:38.127143-05:00"
			}""";

	static final String DOCUMENT_PROPERTY_CARD = """
			{
			  "document_id": "019a2f4e-9a2b-7c3d-8e4f-2b3c4d5e6f70",
			  "document_type": "PROPERTY_CARD",
			  "owner_type": "VEHICLE",
			  "owner_id": "01960000-0000-7000-8000-000000000001",
			  "document_number": "TP-998877",
			  "issuing_entity": "Tránsito de Cali",
			  "issue_date": "2020-05-10",
			  "expiration_date": null,
			  "license_category": null,
			  "status": "VALID",
			  "days_remaining": null,
			  "previous_document_id": null,
			  "cancellation_reason": null,
			  "cancelled_at": null,
			  "created_at": "2026-12-06T10:22:38.225436-05:00",
			  "updated_at": "2026-12-06T10:22:38.225436-05:00"
			}""";

	static final String DOCUMENT_DRIVER_LICENSE = """
			{
			  "document_id": "019a2f4e-ab3c-7d4e-9f50-3c4d5e6f7081",
			  "document_type": "DRIVER_LICENSE",
			  "owner_type": "DRIVER",
			  "owner_id": "01960000-0000-7000-8000-000000000101",
			  "document_number": "LIC-1020304050",
			  "issuing_entity": "Secretaría de Movilidad de Cali",
			  "issue_date": "2024-03-01",
			  "expiration_date": "2034-03-01",
			  "license_category": "C1",
			  "status": "VALID",
			  "days_remaining": 2642,
			  "previous_document_id": null,
			  "cancellation_reason": null,
			  "cancelled_at": null,
			  "created_at": "2026-12-06T10:22:38.266824-05:00",
			  "updated_at": "2026-12-06T10:22:38.266824-05:00"
			}""";

	static final String DOCUMENT_EXPIRED = """
			{
			  "document_id": "019a2f4e-bc4d-7e5f-a061-4d5e6f708192",
			  "document_type": "SOAT",
			  "owner_type": "VEHICLE",
			  "owner_id": "01960000-0000-7000-8000-000000000002",
			  "document_number": "AT-VENCIDO-1",
			  "issuing_entity": "Seguros Demo S.A.",
			  "issue_date": "2025-10-01",
			  "expiration_date": "2026-10-20",
			  "license_category": null,
			  "status": "EXPIRED",
			  "days_remaining": -47,
			  "previous_document_id": null,
			  "cancellation_reason": null,
			  "cancelled_at": null,
			  "created_at": "2026-12-06T10:22:38.298966-05:00",
			  "updated_at": "2026-12-06T10:22:38.298966-05:00"
			}""";

	static final String DOCUMENT_CANCELLED = """
			{
			  "document_id": "019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f",
			  "document_type": "SOAT",
			  "owner_type": "VEHICLE",
			  "owner_id": "01960000-0000-7000-8000-000000000001",
			  "document_number": "AT-1300-0045-2026",
			  "issuing_entity": "Seguros Demo S.A.",
			  "issue_date": "2026-10-01",
			  "expiration_date": "2027-09-30",
			  "license_category": null,
			  "status": "CANCELLED",
			  "days_remaining": null,
			  "previous_document_id": null,
			  "cancellation_reason": "Se registró con la placa de otro vehículo",
			  "cancelled_at": "2026-12-06T11:10:00-05:00",
			  "created_at": "2026-12-06T10:22:38.127143-05:00",
			  "updated_at": "2026-12-06T11:10:00-05:00"
			}""";

	static final String DOCUMENT_CORRECTED = """
			{
			  "document_id": "019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f",
			  "document_type": "SOAT",
			  "owner_type": "VEHICLE",
			  "owner_id": "01960000-0000-7000-8000-000000000001",
			  "document_number": "AT-1300-0045-2026",
			  "issuing_entity": "Seguros Demo S.A.S.",
			  "issue_date": "2026-10-01",
			  "expiration_date": "2027-10-15",
			  "license_category": null,
			  "status": "VALID",
			  "days_remaining": 313,
			  "previous_document_id": null,
			  "cancellation_reason": null,
			  "cancelled_at": null,
			  "created_at": "2026-12-06T10:22:38.127143-05:00",
			  "updated_at": "2026-12-06T10:40:12.345678-05:00"
			}""";

	static final String DOCUMENT_RENEWED = """
			{
			  "document_id": "019a3b10-2c4d-7e5f-8a6b-7c8d9e0f1a2b",
			  "document_type": "SOAT",
			  "owner_type": "VEHICLE",
			  "owner_id": "01960000-0000-7000-8000-000000000001",
			  "document_number": "AT-1300-0099-2027",
			  "issuing_entity": "Seguros Demo S.A.",
			  "issue_date": "2026-10-25",
			  "expiration_date": "2028-09-24",
			  "license_category": null,
			  "status": "VALID",
			  "days_remaining": 658,
			  "previous_document_id": "019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f",
			  "cancellation_reason": null,
			  "cancelled_at": null,
			  "created_at": "2026-12-06T12:00:00.000000-05:00",
			  "updated_at": "2026-12-06T12:00:00.000000-05:00"
			}""";

	static final String DOCUMENT_PAGE = """
			{
			  "content": [
			    {
			      "document_id": "019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f",
			      "document_type": "SOAT",
			      "owner_type": "VEHICLE",
			      "owner_id": "01960000-0000-7000-8000-000000000001",
			      "document_number": "AT-1300-0045-2026",
			      "issuing_entity": "Seguros Demo S.A.",
			      "issue_date": "2026-10-01",
			      "expiration_date": "2027-09-30",
			      "license_category": null,
			      "status": "VALID",
			      "days_remaining": 298,
			      "previous_document_id": null,
			      "cancellation_reason": null,
			      "cancelled_at": null,
			      "created_at": "2026-12-06T10:22:38.127143-05:00",
			      "updated_at": "2026-12-06T10:22:38.127143-05:00"
			    }
			  ],
			  "page": 0,
			  "size": 20,
			  "total_elements": 1,
			  "total_pages": 1
			}""";

	static final String DOCUMENT_PAGE_EMPTY = """
			{
			  "content": [],
			  "page": 0,
			  "size": 20,
			  "total_elements": 0,
			  "total_pages": 0
			}""";

	// -- Consultas de gestión ----------------------------------------------------------------------------------

	static final String EXPIRING_SOON = """
			{
			  "horizon_days": 30,
			  "evaluated_on": "2026-12-06",
			  "content": [
			    {
			      "document_id": "019a2f4e-cd5e-7f60-b172-5e6f708192a3",
			      "document_type": "TECHNICAL_INSPECTION",
			      "owner_type": "VEHICLE",
			      "owner_id": "01960000-0000-7000-8000-000000000001",
			      "document_number": "RTM-554433",
			      "license_plate": "ABC123",
			      "full_name": null,
			      "expiration_date": "2026-12-20",
			      "days_remaining": 14,
			      "status": "EXPIRING_SOON"
			    },
			    {
			      "document_id": "019a2f4e-de6f-7071-8283-6f708192a3b4",
			      "document_type": "DRIVER_LICENSE",
			      "owner_type": "DRIVER",
			      "owner_id": "01960000-0000-7000-8000-000000000101",
			      "document_number": "LIC-1020304050",
			      "license_plate": null,
			      "full_name": "Conductor Demo Activo",
			      "expiration_date": "2026-12-31",
			      "days_remaining": 25,
			      "status": "EXPIRING_SOON"
			    }
			  ],
			  "page": 0,
			  "size": 20,
			  "total_elements": 2,
			  "total_pages": 1
			}""";

	static final String COMPLIANCE_COMPLIANT = """
			{
			  "owner_type": "VEHICLE",
			  "owner_id": "01960000-0000-7000-8000-000000000001",
			  "evaluated_on": "2026-12-06",
			  "compliant": true,
			  "documents": [
			    {
			      "document_id": "019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f",
			      "document_type": "SOAT",
			      "status": "VALID",
			      "expiration_date": "2027-09-30",
			      "days_remaining": 298
			    },
			    {
			      "document_id": "019a2f4e-cd5e-7f60-b172-5e6f708192a3",
			      "document_type": "TECHNICAL_INSPECTION",
			      "status": "VALID",
			      "expiration_date": "2027-03-15",
			      "days_remaining": 99
			    },
			    {
			      "document_id": "019a2f4e-9a2b-7c3d-8e4f-2b3c4d5e6f70",
			      "document_type": "PROPERTY_CARD",
			      "status": "VALID",
			      "expiration_date": null,
			      "days_remaining": null
			    }
			  ],
			  "missing_documents": []
			}""";

	static final String COMPLIANCE_MISSING = """
			{
			  "owner_type": "VEHICLE",
			  "owner_id": "01960000-0000-7000-8000-000000000003",
			  "evaluated_on": "2026-12-06",
			  "compliant": false,
			  "documents": [],
			  "missing_documents": ["SOAT", "TECHNICAL_INSPECTION", "PROPERTY_CARD"]
			}""";

	static final String VALIDITY_CHECK = """
			{
			  "page": 0,
			  "size": 20,
			  "total_elements": 1,
			  "total_pages": 1,
			  "data": [
			    {
			      "owner_id": "01960000-0000-7000-8000-000000000001",
			      "license_plate": "ABC123",
			      "full_name": null,
			      "documents": [
			        { "document_type": "SOAT", "expiration_date": "2027-09-30" },
			        { "document_type": "TECHNICAL_INSPECTION", "expiration_date": "2027-03-15" },
			        { "document_type": "PROPERTY_CARD", "expiration_date": null }
			      ]
			    }
			  ]
			}""";

	static final String VALIDITY_CHECK_EMPTY = """
			{
			  "page": 0,
			  "size": 20,
			  "total_elements": 0,
			  "total_pages": 0,
			  "data": []
			}""";

	// -- Errores (Problem Details, RFC 9457) --------------------------------------------------------------------

	static final String ERROR_MALFORMED_JSON = """
			{
			  "title": "Solicitud mal formada",
			  "status": 400,
			  "detail": "El cuerpo de la solicitud no es un JSON válido o tiene tipos de dato incorrectos.",
			  "instance": "/documents"
			}""";

	static final String ERROR_INVALID_ID = """
			{
			  "title": "Parámetro inválido",
			  "status": 400,
			  "detail": "El identificador debe ser un UUID válido",
			  "instance": "/documents/abc"
			}""";

	static final String ERROR_INVALID_FILTER = """
			{
			  "title": "Parámetro inválido",
			  "status": 400,
			  "detail": "Valor de filtro no válido: status",
			  "instance": "/documents"
			}""";

	static final String ERROR_INVALID_SIZE = """
			{
			  "title": "Parámetro inválido",
			  "status": 400,
			  "detail": "El parámetro size debe estar entre 1 y 100",
			  "instance": "/documents"
			}""";

	static final String ERROR_INVALID_DAYS = """
			{
			  "title": "Parámetro inválido",
			  "status": 400,
			  "detail": "El parámetro days debe ser un entero entre 1 y 365",
			  "instance": "/documents/expiring-soon"
			}""";

	static final String ERROR_COMPLIANCE_PARAMETERS = """
			{
			  "title": "Parámetro inválido",
			  "status": 400,
			  "detail": "Los parámetros owner_type y owner_id son obligatorios y válidos",
			  "instance": "/documents/compliance"
			}""";

	static final String ERROR_VALIDITY_MISSING_DATE = """
			{
			  "title": "Parámetro inválido",
			  "status": 400,
			  "detail": "El parámetro 'valid_until' es obligatorio y debe tener formato YYYY-MM-DD.",
			  "instance": "/documents/validity-check"
			}""";

	static final String ERROR_NOT_FOUND = """
			{
			  "title": "Recurso no encontrado",
			  "status": 404,
			  "detail": "Documento no encontrado",
			  "instance": "/documents/01960000-0000-7000-8000-0000000000ff"
			}""";

	static final String ERROR_OWNER_NOT_FOUND = """
			{
			  "title": "Recurso no encontrado",
			  "status": 404,
			  "detail": "Propietario no encontrado",
			  "instance": "/documents/compliance"
			}""";

	static final String ERROR_DUPLICATE_NUMBER = """
			{
			  "title": "Conflicto",
			  "status": 409,
			  "detail": "Ya existe un documento SOAT no anulado con ese document_number",
			  "instance": "/documents"
			}""";

	static final String ERROR_ACTIVE_DOCUMENT_EXISTS = """
			{
			  "title": "Conflicto",
			  "status": 409,
			  "detail": "El propietario ya tiene un documento SOAT activo. Para cambiarlo use la renovación",
			  "instance": "/documents"
			}""";

	static final String ERROR_ACTIVE_LICENSE_EXISTS = """
			{
			  "title": "Conflicto",
			  "status": 409,
			  "detail": "El conductor ya tiene una licencia vigente; use la renovación",
			  "instance": "/documents"
			}""";

	static final String ERROR_FINAL_STATE = """
			{
			  "title": "Conflicto",
			  "status": 409,
			  "detail": "El documento no se puede modificar en su estado actual",
			  "instance": "/documents/019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f"
			}""";

	static final String ERROR_RENEW_DUPLICATE_NUMBER = """
			{
			  "title": "Conflicto",
			  "status": 409,
			  "detail": "Ya existe un documento con ese tipo y número",
			  "instance": "/documents/019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f/renewals"
			}""";

	static final String ERROR_RENEW_NOT_RENEWABLE_STATE = """
			{
			  "title": "Conflicto",
			  "status": 409,
			  "detail": "Solo se pueden renovar documentos vigentes, por vencer o vencidos",
			  "instance": "/documents/019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f/renewals"
			}""";

	static final String ERROR_INVALID_FIELDS = """
			{
			  "title": "Datos inválidos",
			  "status": 422,
			  "detail": "La solicitud tiene campos que no cumplen las validaciones.",
			  "instance": "/documents",
			  "detalles": [
			    { "campo": "document_type", "mensaje": "Es obligatorio" },
			    { "campo": "issue_date", "mensaje": "Es obligatoria" }
			  ]
			}""";

	static final String ERROR_EXPIRATION_REQUIRED = """
			{
			  "title": "Regla de negocio no cumplida",
			  "status": 422,
			  "detail": "expiration_date es obligatoria para el tipo SOAT",
			  "instance": "/documents"
			}""";

	static final String ERROR_OWNER_NOT_ACTIVE = """
			{
			  "title": "Regla de negocio no cumplida",
			  "status": 422,
			  "detail": "El propietario VEHICLE 01960000-0000-7000-8000-000000000003 no existe o \
			no está activo en la réplica local",
			  "instance": "/documents"
			}""";

	static final String ERROR_TYPE_OWNER_MISMATCH = """
			{
			  "title": "Regla de negocio no cumplida",
			  "status": 422,
			  "detail": "El tipo de documento no corresponde al tipo de propietario",
			  "instance": "/documents"
			}""";

	static final String ERROR_CORRECTION_EMPTY = """
			{
			  "title": "Regla de negocio no cumplida",
			  "status": 422,
			  "detail": "Debe proporcionar al menos un campo modificable",
			  "instance": "/documents/019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f"
			}""";

	static final String ERROR_CORRECTION_IMMUTABLE = """
			{
			  "title": "Regla de negocio no cumplida",
			  "status": 422,
			  "detail": "El tipo y el propietario del documento no se pueden modificar",
			  "instance": "/documents/019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f"
			}""";

	static final String ERROR_CORRECTION_BAD_DATE = """
			{
			  "title": "Datos inválidos",
			  "status": 422,
			  "detail": "Los datos del documento no son válidos",
			  "instance": "/documents/019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f",
			  "type": "about:blank",
			  "detalles": [
			    { "campo": "expiration_date", "mensaje": "Debe tener el formato YYYY-MM-DD" }
			  ]
			}""";

	static final String ERROR_CANCELLATION_REASON = """
			{
			  "title": "Datos inválidos",
			  "status": 422,
			  "detail": "El motivo de anulación es obligatorio y debe tener entre 10 y 200 caracteres",
			  "instance": "/documents/019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f/cancellation",
			  "type": "about:blank",
			  "detalles": [
			    { "campo": "reason", "mensaje": "Debe tener entre 10 y 200 caracteres" }
			  ]
			}""";

	static final String ERROR_RENEW_PROPERTY_CARD = """
			{
			  "title": "Regla de negocio no cumplida",
			  "status": 422,
			  "detail": "La tarjeta de propiedad no se renueva",
			  "instance": "/documents/019a2f4e-9a2b-7c3d-8e4f-2b3c4d5e6f70/renewals"
			}""";

	static final String ERROR_RENEW_EXPIRATION_NOT_AFTER = """
			{
			  "title": "Regla de negocio no cumplida",
			  "status": 422,
			  "detail": "La nueva fecha de vencimiento debe ser posterior a la del documento anterior",
			  "instance": "/documents/019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f/renewals"
			}""";

	static final String ERROR_RENEW_EXPIRATION_NOT_FUTURE = """
			{
			  "title": "Regla de negocio no cumplida",
			  "status": 422,
			  "detail": "La nueva fecha de vencimiento debe ser futura",
			  "instance": "/documents/019a2f4e-bc4d-7e5f-a061-4d5e6f708192/renewals"
			}""";

	static final String ERROR_RENEW_INVALID_NUMBER = """
			{
			  "title": "Datos inválidos",
			  "status": 422,
			  "detail": "La solicitud tiene campos que no cumplen las validaciones.",
			  "instance": "/documents/019a2f4e-8b1c-7d2a-9e3f-1a2b3c4d5e6f/renewals",
			  "detalles": [
			    {
			      "campo": "document_number",
			      "mensaje": "Debe tener entre 5 y 30 caracteres: letras, dígitos o guiones"
			    }
			  ]
			}""";

	static final String ERROR_VALIDITY_PAST_DATE = """
			{
			  "title": "Regla de negocio no cumplida",
			  "status": 422,
			  "detail": "valid_until no puede ser anterior a la fecha actual (2026-12-06).",
			  "instance": "/documents/validity-check"
			}""";

	static final String ERROR_INTERNAL = """
			{
			  "title": "Error interno",
			  "status": 500,
			  "detail": "Ocurrió un error inesperado. Use el X-Correlation-Id para rastrearlo.",
			  "instance": "/documents"
			}""";

	static final String ERROR_UNAVAILABLE = """
			{
			  "title": "Servicio no disponible",
			  "status": 503,
			  "detail": "El servicio no puede atender la solicitud en este momento. Intente de nuevo más tarde.",
			  "instance": "/documents"
			}""";

}
