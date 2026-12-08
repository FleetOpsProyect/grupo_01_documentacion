package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Pone al usuario autenticado en el MDC ({@code user_sub} y {@code username}): todos los logs de la petición dicen
 * quién la hizo (por ejemplo, quién anuló un documento). Corre después de validar el token; en {@code DEBUG} registra
 * cada autenticación correcta con sus grupos.
 */
public final class AuthenticatedUserMdcFilter extends OncePerRequestFilter {

	public static final String MDC_USER_SUB = "user_sub";

	public static final String MDC_USERNAME = "username";

	private static final Logger log = LoggerFactory.getLogger(AuthenticatedUserMdcFilter.class);

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (!(authentication instanceof JwtAuthenticationToken token)) {
			filterChain.doFilter(request, response);
			return;
		}
		Jwt jwt = token.getToken();
		String username = username(jwt);
		MDC.put(MDC_USER_SUB, jwt.getSubject());
		if (username != null) {
			MDC.put(MDC_USERNAME, username);
		}
		log.debug("Token válido: {} {} sub={} username={} grupos={}", request.getMethod(), request.getRequestURI(),
				jwt.getSubject(), username, jwt.getClaimAsStringList(SecurityFailureHandler.GROUPS_CLAIM));
		try {
			filterChain.doFilter(request, response);
		}
		finally {
			MDC.remove(MDC_USER_SUB);
			MDC.remove(MDC_USERNAME);
		}
	}

	/**
	 * Nombre de usuario de Cognito: {@code cognito:username} en el ID token, {@code username} en el access token.
	 */
	static String username(Jwt jwt) {
		String username = jwt.getClaimAsString("cognito:username");
		return (username != null) ? username : jwt.getClaimAsString("username");
	}

}
