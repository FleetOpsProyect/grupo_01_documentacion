package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;

/**
 * Lee el token de la cabecera {@code Authorization}. Acepta la forma estándar {@code Bearer <jwt>} y también el JWT
 * solo, porque el Lambda authorizer del API Gateway admite las dos y el frontend puede enviar cualquiera. No lee el
 * token de la URL ni del cuerpo.
 */
public final class CognitoBearerTokenResolver implements BearerTokenResolver {

	/**
	 * Mensaje de la excepción para una cabecera mal formada; {@link AuthFailureReason} lo reconoce.
	 */
	static final String MALFORMED_HEADER = "Cabecera Authorization mal formada";

	private static final Pattern BEARER = Pattern.compile("^Bearer +(?<token>\\S+)$", Pattern.CASE_INSENSITIVE);

	private static final Pattern JWT = Pattern.compile("^[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+$");

	@Override
	public String resolve(HttpServletRequest request) {
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (header == null || header.isBlank()) {
			return null;
		}
		String token = extract(header);
		if (token == null) {
			throw new InvalidBearerTokenException(MALFORMED_HEADER);
		}
		return token;
	}

	/**
	 * El JWT de la cabecera, o {@code null} si no hay uno con forma válida. No lanza excepciones: también lo usa el
	 * diagnóstico de los rechazos.
	 */
	static String extract(String header) {
		if (header == null) {
			return null;
		}
		String value = header.strip();
		Matcher bearer = BEARER.matcher(value);
		if (bearer.matches()) {
			value = bearer.group("token");
		}
		return JWT.matcher(value).matches() ? value : null;
	}

}
