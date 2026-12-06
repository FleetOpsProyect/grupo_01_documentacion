package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Esquema OpenAPI del cuerpo de todos los errores: Problem Details (RFC 9457) con el detalle por campo en
 * {@code detalles} (DAS sec. 7). <b>Solo documenta</b>: en ejecución el cuerpo lo arma
 * {@link GlobalExceptionHandler} con {@code org.springframework.http.ProblemDetail}.
 *
 * @param type siempre {@code about:blank}; algunas respuestas lo omiten
 * @param title resumen corto y estable del tipo de error
 * @param status código HTTP
 * @param detail explicación en español de este caso concreto
 * @param instance ruta de la petición
 * @param detalles detalle por campo; solo en errores de validación
 */
@Schema(name = "ProblemDetails",
		description = "Error en formato Problem Details (RFC 9457). Los mensajes van en español; en las validaciones "
				+ "de campos, «detalles» indica qué campo falló y por qué. Toda respuesta de error lleva "
				+ "X-Correlation-Id.")
public record ProblemDetailsResponse(
		@Schema(description = "Tipo del problema. Siempre «about:blank»; algunas respuestas lo omiten.",
				example = "about:blank") String type,
		@Schema(description = "Resumen corto del error.", example = "Datos inválidos") String title,
		@Schema(description = "Código de estado HTTP.", example = "422") int status,
		@Schema(description = "Explicación del error en este caso.",
				example = "La solicitud tiene campos que no cumplen las validaciones.") String detail,
		@Schema(description = "Ruta de la petición que falló.", example = "/documents") String instance,
		@Schema(description = "Detalle por campo. Solo viene en errores de validación (422).",
				nullable = true) List<FieldError> detalles) {

	/**
	 * Un campo que no cumplió la validación.
	 *
	 * @param campo nombre del campo tal como viaja en el JSON (snake_case)
	 * @param mensaje qué regla incumplió
	 */
	@Schema(name = "FieldError", description = "Campo que no cumplió la validación.")
	public record FieldError(
			@Schema(description = "Campo del contrato (snake_case).", example = "issue_date") String campo,
			@Schema(description = "Regla incumplida.", example = "Es obligatoria") String mensaje) {
	}

}
