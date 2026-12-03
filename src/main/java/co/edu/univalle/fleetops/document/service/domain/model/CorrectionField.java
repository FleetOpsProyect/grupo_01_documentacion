package co.edu.univalle.fleetops.document.service.domain.model;

/**
 * Representa un campo de una corrección parcial (HU-DOC-04).
 *
 * @param <T> tipo del valor
 * @param present indica si el campo fue proporcionado
 * @param value valor proporcionado, que puede ser nulo
 */
public record CorrectionField<T>(boolean present, T value) {

	public CorrectionField {
		if (!present && value != null) {
			throw new IllegalArgumentException(
					"Un campo ausente no puede contener un valor");
		}
	}

	/**
	 * Crea un campo ausente en la corrección.
	 * @param <T> tipo del valor
	 * @return campo ausente
	 */
	public static <T> CorrectionField<T> absent() {
		return new CorrectionField<>(false, null);
	}

	/**
	 * Crea un campo presente, incluso si su valor es nulo.
	 * @param <T> tipo del valor
	 * @param value valor proporcionado
	 * @return campo presente
	 */
	public static <T> CorrectionField<T> of(T value) {
		return new CorrectionField<>(true, value);
	}

	/**
	 * Retorna el nuevo valor si está presente o conserva el original.
	 * @param original valor original del documento
	 * @return valor resultante
	 */
	public T resolve(T original) {
		return this.present ? this.value : original;
	}

}
