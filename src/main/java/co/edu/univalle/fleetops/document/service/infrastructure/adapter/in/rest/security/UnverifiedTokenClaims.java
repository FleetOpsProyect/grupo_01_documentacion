package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security;

import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Datos de un token rechazado, leídos <b>sin verificar la firma</b> y solo para el log: permiten comparar lo que llegó
 * con lo configurado (otro pool, otro app client, ID token en vez de access token, vencido). Nunca se usan para
 * autorizar. Solo se leen campos no sensibles: el email, el nombre o el token completo no se registran.
 *
 * @param kid clave con que se firmó
 * @param issuer {@code iss}
 * @param tokenUse {@code token_use}
 * @param client app client: {@code aud} (ID token) o {@code client_id} (access token)
 * @param expiresAt {@code exp}
 * @param subject {@code sub}: identificador opaco del usuario en el pool
 */
record UnverifiedTokenClaims(String kid, String issuer, String tokenUse, String client, Instant expiresAt,
		String subject) {

	static final UnverifiedTokenClaims NONE = new UnverifiedTokenClaims(null, null, null, null, null, null);

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private static final int MAX_LENGTH = 200;

	/**
	 * Lee los datos del token, o {@link #NONE} si no se puede. Nunca lanza excepciones.
	 */
	static UnverifiedTokenClaims of(String token) {
		if (token == null) {
			return NONE;
		}
		try {
			String[] parts = token.split("\\.");
			JsonNode header = decode(parts[0]);
			JsonNode payload = decode(parts[1]);
			String client = text(payload.path("client_id"));
			if (client == null) {
				client = audience(payload.path("aud"));
			}
			JsonNode exp = payload.path("exp");
			return new UnverifiedTokenClaims(text(header.path("kid")), text(payload.path("iss")),
					text(payload.path("token_use")), client,
					exp.isNumber() ? Instant.ofEpochSecond(exp.longValue()) : null, text(payload.path("sub")));
		}
		catch (RuntimeException ex) {
			return NONE;
		}
	}

	/**
	 * Campos para el log, sin los vacíos.
	 */
	Map<String, Object> asLogFields() {
		Map<String, Object> fields = new LinkedHashMap<>();
		put(fields, "token.kid", this.kid);
		put(fields, "token.iss", this.issuer);
		put(fields, "token.token_use", this.tokenUse);
		put(fields, "token.client", this.client);
		put(fields, "token.exp", this.expiresAt);
		put(fields, "token.sub", this.subject);
		return fields;
	}

	private static void put(Map<String, Object> fields, String key, Object value) {
		if (value != null) {
			fields.put(key, value);
		}
	}

	private static JsonNode decode(String part) {
		return MAPPER.readTree(Base64.getUrlDecoder().decode(part));
	}

	private static String audience(JsonNode aud) {
		if (!aud.isArray()) {
			return text(aud);
		}
		StringJoiner joiner = new StringJoiner(",");
		aud.forEach(value -> joiner.add(String.valueOf(text(value))));
		return sanitize(joiner.toString());
	}

	private static String text(JsonNode value) {
		return value.isString() ? sanitize(value.stringValue()) : null;
	}

	/**
	 * El token lo controla quien llama: se acota el largo y se quitan los saltos de línea para no falsear el log.
	 */
	private static String sanitize(String value) {
		String clean = value.replaceAll("[\\r\\n\\t]", "_");
		return (clean.length() > MAX_LENGTH) ? clean.substring(0, MAX_LENGTH) + "…" : clean;
	}

}
