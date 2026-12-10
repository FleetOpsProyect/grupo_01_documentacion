package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.spi.LoggingEventBuilder;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

/**
 * Responde y registra los rechazos de seguridad con el formato de errores de la API (Problem Details, RFC 9457, en
 * español):
 * <ul>
 * <li><b>401</b> sin token o con un token inválido. El motivo exacto ({@link AuthFailureReason}) y los datos no
 * sensibles del token van al log, no a la respuesta.</li>
 * <li><b>403</b> con un token válido sin el grupo requerido. El log indica los grupos que traía.</li>
 * <li><b>503</b> si no se pudo descargar el JWKS de Cognito: es un problema de red, no del token, y se registra como
 * ERROR.</li>
 * </ul>
 * Cada rechazo incrementa {@code fleetops.security.auth.failures} con el motivo. El {@code X-Correlation-Id} ya lo puso
 * {@code CorrelationIdFilter}, que corre antes que la seguridad: permite encontrar el log de una respuesta concreta.
 */
public final class SecurityFailureHandler
		implements AuthenticationEntryPoint, AccessDeniedHandler, AuthenticationFailureHandler {

	static final String METRIC = "fleetops.security.auth.failures";

	static final String GROUPS_CLAIM = "cognito:groups";

	private static final Logger log = LoggerFactory.getLogger(SecurityFailureHandler.class);

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private final String requiredGroup;

	private final URI jwkSetUri;

	private final MeterRegistry meterRegistry;

	public SecurityFailureHandler(String requiredGroup, URI jwkSetUri, MeterRegistry meterRegistry) {
		this.requiredGroup = requiredGroup;
		this.jwkSetUri = jwkSetUri;
		this.meterRegistry = meterRegistry;
		// Todos los motivos arrancan en 0: así Prometheus cuenta también el primer rechazo de cada uno
		// (increase() necesita una muestra anterior) y el dashboard muestra 0 en vez de «sin datos»
		for (AuthFailureReason reason : AuthFailureReason.values()) {
			counter(reason);
		}
	}

	/**
	 * Sin token, o el filtro del token lo rechazó.
	 */
	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException exception) throws IOException {
		AuthFailureReason reason = AuthFailureReason.of(exception);
		count(reason);
		if (reason == AuthFailureReason.IDP_UNAVAILABLE) {
			log.atError()
				.setCause(exception.getCause())
				.addKeyValue("security.reason", reason)
				.addKeyValue("security.jwks_uri", this.jwkSetUri)
				.addKeyValue("http.method", request.getMethod())
				.addKeyValue("url.path", request.getRequestURI())
				.log("No se pudo validar el token: el JWKS de Cognito no responde ({}). Revise la salida a internet "
						+ "de la instancia y COGNITO_ISSUER_URI", this.jwkSetUri);
			write(request, response, HttpStatus.SERVICE_UNAVAILABLE, "Servicio no disponible",
					"No se pudo validar el token: el proveedor de identidad no responde. Intente de nuevo más tarde.",
					null);
			return;
		}
		UnverifiedTokenClaims claims = UnverifiedTokenClaims
			.of(CognitoBearerTokenResolver.extract(request.getHeader(HttpHeaders.AUTHORIZATION)));
		LoggingEventBuilder event = log.atWarn()
			.addKeyValue("security.reason", reason)
			.addKeyValue("http.method", request.getMethod())
			.addKeyValue("url.path", request.getRequestURI());
		claims.asLogFields().forEach(event::addKeyValue);
		event.log("Petición rechazada con 401 ({}): {} {} {}", reason, request.getMethod(), request.getRequestURI(),
				claims.asLogFields());
		write(request, response, HttpStatus.UNAUTHORIZED, "No autenticado",
				"La petición requiere un token válido de Cognito en la cabecera Authorization.",
				wwwAuthenticate(reason));
	}

	/**
	 * El filtro del token falló al validarlo: mismo tratamiento que {@link #commence}.
	 */
	@Override
	public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException exception) throws IOException {
		commence(request, response, exception);
	}

	/**
	 * Token válido sin el grupo requerido.
	 */
	@Override
	public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException exception)
			throws IOException {
		count(AuthFailureReason.MISSING_GROUP);
		Map<String, Object> user = user(SecurityContextHolder.getContext().getAuthentication());
		LoggingEventBuilder event = log.atWarn()
			.addKeyValue("security.reason", AuthFailureReason.MISSING_GROUP)
			.addKeyValue("security.required_group", this.requiredGroup)
			.addKeyValue("http.method", request.getMethod())
			.addKeyValue("url.path", request.getRequestURI());
		user.forEach(event::addKeyValue);
		event.log("Petición rechazada con 403 (MISSING_GROUP): {} {} requiere el grupo {}; el usuario trae {}",
				request.getMethod(), request.getRequestURI(), this.requiredGroup, user);
		write(request, response, HttpStatus.FORBIDDEN, "Acceso denegado",
				"El usuario no pertenece al grupo autorizado para esta operación.",
				"Bearer error=\"insufficient_scope\"");
	}

	private static Map<String, Object> user(Authentication authentication) {
		Map<String, Object> user = new LinkedHashMap<>();
		if (authentication instanceof JwtAuthenticationToken token) {
			Jwt jwt = token.getToken();
			user.put("user.sub", jwt.getSubject());
			user.put("user.name", AuthenticatedUserMdcFilter.username(jwt));
			List<String> groups = jwt.getClaimAsStringList(GROUPS_CLAIM);
			user.put("user.groups", (groups != null) ? groups : List.of());
		}
		return user;
	}

	private static String wwwAuthenticate(AuthFailureReason reason) {
		return switch (reason) {
			case MISSING_TOKEN -> "Bearer";
			case MALFORMED_HEADER -> "Bearer error=\"invalid_request\"";
			default -> "Bearer error=\"invalid_token\"";
		};
	}

	private void count(AuthFailureReason reason) {
		counter(reason).increment();
	}

	private Counter counter(AuthFailureReason reason) {
		return Counter.builder(METRIC)
			.description("Peticiones rechazadas por la seguridad de la API, por motivo")
			.tag("reason", reason.name())
			.register(this.meterRegistry);
	}

	private static void write(HttpServletRequest request, HttpServletResponse response, HttpStatus status,
			String title, String detail, String wwwAuthenticate) throws IOException {
		if (response.isCommitted()) {
			return;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("type", "about:blank");
		body.put("title", title);
		body.put("status", status.value());
		body.put("detail", detail);
		body.put("instance", request.getRequestURI());
		response.setStatus(status.value());
		if (wwwAuthenticate != null) {
			response.setHeader(HttpHeaders.WWW_AUTHENTICATE, wwwAuthenticate);
		}
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.getOutputStream().write(MAPPER.writeValueAsBytes(body));
	}

}
