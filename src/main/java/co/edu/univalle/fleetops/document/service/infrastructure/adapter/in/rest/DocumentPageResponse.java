package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Esquema OpenAPI de la página de {@code GET /documents} (HU-DOC-03). <b>Solo documenta</b>: en ejecución el
 * controller devuelve {@code PageResult<DocumentResponse>}, del núcleo de la aplicación, que no puede depender de las
 * anotaciones de OpenAPI. La prueba {@code OpenApiContractTest} verifica que ambos tengan los mismos campos.
 *
 * @param content documentos de la página
 * @param page número de página, desde 0
 * @param size elementos por página
 * @param totalElements total de resultados, sumando todas las páginas
 * @param totalPages total de páginas
 */
@Schema(name = "DocumentPage", description = "Página de documentos con sus datos de paginación.")
public record DocumentPageResponse(
		@Schema(description = "Documentos de la página; vacío si no hay resultados.") List<DocumentResponse> content,
		@Schema(description = "Número de página, desde 0.", example = "0") int page,
		@Schema(description = "Elementos por página (1 a 100).", example = "20") int size,
		@Schema(description = "Total de resultados, sumando todas las páginas.", example = "1") long totalElements,
		@Schema(description = "Total de páginas.", example = "1") int totalPages) {
}
