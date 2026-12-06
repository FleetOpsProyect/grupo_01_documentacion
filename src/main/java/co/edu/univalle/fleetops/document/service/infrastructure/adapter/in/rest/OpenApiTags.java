package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

/**
 * Nombres de las etiquetas de la documentación OpenAPI. Los usan los controllers y {@code OpenApiConfiguration}, para
 * que una operación no quede en una etiqueta que no existe.
 */
public final class OpenApiTags {

	/** Registro, consulta, corrección, anulación y renovación (HU-DOC-01 a 05). */
	public static final String DOCUMENTS = "Documentos";

	/** Documentos por vencer, cumplimiento y vigencia (HU-DOC-08, 09 y 12). */
	public static final String MANAGEMENT = "Consultas de gestión";

	/** Salud del servicio (HU-DOC-11). */
	public static final String OPERATION = "Operación";

	private OpenApiTags() {
	}

}
