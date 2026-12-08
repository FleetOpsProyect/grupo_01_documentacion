package co.edu.univalle.fleetops.document.service.infrastructure.config;

import java.time.Clock;
import java.time.Duration;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.client.RestTemplate;

import co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security.AuthenticatedUserMdcFilter;
import co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security.CognitoBearerTokenResolver;
import co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security.CognitoJwtValidator;
import co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security.SecurityFailureHandler;

/**
 * Seguridad de la API (SECURITY_ENABLED, activa por defecto).
 *
 * <p><b>Activa:</b> dos cadenas de filtros.
 * <ol>
 * <li>Públicas, <b>sin leer el token</b> aunque venga: {@code GET /documents/validity-check} (le basta el secreto
 * del API Gateway que valida Caddy), {@code /health}, {@code /prometheus}, {@code /error} y Swagger.</li>
 * <li>Todo lo demás: JWT de Cognito válido (firma RS256 contra el JWKS del pool, vencimiento, emisor,
 * {@code token_use} y app client) y el grupo requerido en {@code cognito:groups}.</li>
 * </ol>
 *
 * <p><b>Desactivada:</b> todo queda abierto, como antes de esta capa, y se avisa en el log al arrancar.
 *
 * <p>En ambos casos: sin sesiones, sin CSRF (API sin cookies) y sin formulario de login.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ApiSecurityProperties.class)
public class SecurityConfiguration {

	static final String ENABLED_PROPERTY = "fleetops.security.enabled";

	private static final Logger log = LoggerFactory.getLogger(SecurityConfiguration.class);

	/**
	 * Configuración común de una API sin estado.
	 *
	 * <p>CSRF se desactiva a propósito (java:S4502 revisado): un ataque CSRF depende de que el navegador adjunte solo
	 * una credencial ambiental (cookie de sesión o Basic). Esta API no tiene sesiones, cookies ni login por
	 * formulario: se autentica únicamente con el JWT en la cabecera {@code Authorization}, que el navegador nunca
	 * envía por su cuenta, y el API Gateway agrega el secreto de origen. Con CSRF activo, los POST del API Gateway
	 * recibirían 403 por no traer el token CSRF.
	 */
	@SuppressWarnings("java:S4502")
	static HttpSecurity stateless(HttpSecurity http) {
		return http.csrf(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.formLogin(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			.requestCache(AbstractHttpConfigurer::disable)
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
	}

	/**
	 * Seguridad desactivada (SECURITY_ENABLED=false): solo para desarrollo y pruebas.
	 */
	@Configuration(proxyBeanMethods = false)
	@ConditionalOnBooleanProperty(name = ENABLED_PROPERTY, havingValue = false)
	static class Disabled {

		@Bean
		SecurityFilterChain openSecurityFilterChain(HttpSecurity http) {
			log.warn("Seguridad DESACTIVADA (SECURITY_ENABLED=false): los endpoints no validan el token de Cognito ni "
					+ "el grupo. Úselo solo en desarrollo o pruebas");
			return stateless(http).authorizeHttpRequests(requests -> requests.anyRequest().permitAll()).build();
		}

	}

	/**
	 * Seguridad activa: JWT de Cognito y grupo requerido.
	 */
	@Configuration(proxyBeanMethods = false)
	@ConditionalOnBooleanProperty(name = ENABLED_PROPERTY, matchIfMissing = true)
	static class Enabled {

		/**
		 * Tiempo máximo para descargar el JWKS de Cognito: si no responde, la petición recibe 503 rápido.
		 */
		static final Duration JWKS_TIMEOUT = Duration.ofSeconds(3);

		/**
		 * El JWKS se descarga con el primer token y queda en caché (Nimbus lo vuelve a pedir si llega un kid
		 * desconocido): el servicio arranca aunque Cognito no responda.
		 */
		@Bean
		JwtDecoder cognitoJwtDecoder(ApiSecurityProperties properties) {
			SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
			requestFactory.setConnectTimeout(JWKS_TIMEOUT);
			requestFactory.setReadTimeout(JWKS_TIMEOUT);
			NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(properties.jwkSetUri().toString())
				.jwsAlgorithm(SignatureAlgorithm.RS256)
				.restOperations(new RestTemplate(requestFactory))
				.build();
			decoder.setJwtValidator(new CognitoJwtValidator(properties, Clock.systemUTC()));
			return decoder;
		}

		@Bean
		SecurityFailureHandler securityFailureHandler(ApiSecurityProperties properties,
				ObjectProvider<MeterRegistry> meterRegistry) {
			return new SecurityFailureHandler(properties.requiredGroup(), properties.jwkSetUri(),
					meterRegistry.getIfAvailable(SimpleMeterRegistry::new));
		}

		@Bean
		@Order(1)
		SecurityFilterChain publicSecurityFilterChain(HttpSecurity http) {
			return stateless(http).securityMatcher(publicRequests())
				.authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
				.build();
		}

		@Bean
		@Order(2)
		SecurityFilterChain jwtSecurityFilterChain(HttpSecurity http, ApiSecurityProperties properties,
				JwtDecoder decoder, SecurityFailureHandler failureHandler) {
			log.info("Seguridad activa: JWT de Cognito con emisor {}, JWKS {}, token_use={}, app clients {} y grupo "
					+ "requerido {}. Sin token: GET /documents/validity-check, /health, /prometheus y Swagger",
					properties.issuerUri(), properties.jwkSetUri(), properties.tokenUse().claimValue(),
					properties.clientIds(), properties.requiredGroup());
			return stateless(http)
				.authorizeHttpRequests(requests -> requests.anyRequest().hasAuthority(properties.requiredGroup()))
				.oauth2ResourceServer(resourceServer -> resourceServer
					.bearerTokenResolver(new CognitoBearerTokenResolver())
					.authenticationEntryPoint(failureHandler)
					.accessDeniedHandler(failureHandler)
					.jwt(jwt -> jwt.decoder(decoder).jwtAuthenticationConverter(groupsAsAuthorities()))
					// Por defecto, un JWKS inaccesible saldría como 500: el manejador lo responde con 503
					.withObjectPostProcessor(new ObjectPostProcessor<BearerTokenAuthenticationFilter>() {

						@Override
						public <O extends BearerTokenAuthenticationFilter> O postProcess(O filter) {
							filter.setAuthenticationFailureHandler(failureHandler);
							return filter;
						}

					}))
				.exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(failureHandler)
					.accessDeniedHandler(failureHandler))
				.addFilterAfter(new AuthenticatedUserMdcFilter(), BearerTokenAuthenticationFilter.class)
				.build();
		}

		/**
		 * Rutas que no leen el token. {@code /prometheus} y {@code /health} también se sirven por el puerto de
		 * gestión, que no se publica fuera de Docker.
		 */
		static RequestMatcher publicRequests() {
			PathPatternRequestMatcher.Builder path = PathPatternRequestMatcher.withDefaults();
			return new OrRequestMatcher(path.matcher(HttpMethod.GET, "/documents/validity-check"),
					path.matcher("/health"), path.matcher("/prometheus"), path.matcher("/error"),
					path.matcher("/swagger-ui.html"), path.matcher("/swagger-ui/**"), path.matcher("/v3/api-docs"),
					path.matcher("/v3/api-docs/**"));
		}

		/**
		 * Los grupos de Cognito son las autoridades, sin prefijo: {@code hasAuthority("FLEET_ADMIN")}.
		 */
		static JwtAuthenticationConverter groupsAsAuthorities() {
			JwtGrantedAuthoritiesConverter groups = new JwtGrantedAuthoritiesConverter();
			groups.setAuthoritiesClaimName("cognito:groups");
			groups.setAuthorityPrefix("");
			JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
			converter.setJwtGrantedAuthoritiesConverter(groups);
			return converter;
		}

	}

}
