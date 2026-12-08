package co.edu.univalle.fleetops.document.service.infrastructure.config;

import java.net.URI;
import java.util.List;
import java.util.Locale;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Seguridad de la API: validación del JWT de Amazon Cognito y grupo requerido. El pool de Cognito y el API Gateway
 * viven en otra cuenta de AWS; las claves públicas (JWKS) del pool son públicas, así que no hace falta ningún permiso
 * entre cuentas. Con {@code enabled=true} se valida al arrancar: sin emisor o sin app client el servicio no arranca, en
 * vez de quedar abierto.
 *
 * @param enabled activa la validación del token (SECURITY_ENABLED). {@code false} solo para desarrollo y pruebas
 * @param issuerUri emisor del pool (COGNITO_ISSUER_URI): {@code https://cognito-idp.<región>.amazonaws.com/<poolId>}
 * @param tokenUse tipo de token que envían los clientes (COGNITO_TOKEN_USE): {@code id} o {@code access}
 * @param clientIds app clients aceptados (COGNITO_CLIENT_IDS, separados por comas)
 * @param requiredGroup grupo de Cognito ({@code cognito:groups}) que autoriza los endpoints protegidos
 * (SECURITY_REQUIRED_GROUP)
 */
@ConfigurationProperties(prefix = "fleetops.security")
public record ApiSecurityProperties(@DefaultValue("true") boolean enabled, String issuerUri,
		@DefaultValue("id") TokenUse tokenUse, List<String> clientIds,
		@DefaultValue("FLEET_ADMIN") String requiredGroup) {

	private static final String DISABLE_HINT = " (o defina SECURITY_ENABLED=false, solo en desarrollo)";

	public ApiSecurityProperties {
		issuerUri = normalizeIssuer(issuerUri);
		clientIds = (clientIds == null) ? List.of()
				: clientIds.stream().map(String::strip).filter(id -> !id.isEmpty()).distinct().toList();
		requiredGroup = (requiredGroup == null) ? null : requiredGroup.strip();
		if (enabled) {
			if (issuerUri == null) {
				throw new IllegalArgumentException(
						"COGNITO_ISSUER_URI es obligatoria con la seguridad activa" + DISABLE_HINT);
			}
			URI uri = URI.create(issuerUri);
			if (!uri.isAbsolute() || uri.getHost() == null
					|| !List.of("https", "http").contains(uri.getScheme().toLowerCase(Locale.ROOT))) {
				throw new IllegalArgumentException("COGNITO_ISSUER_URI debe ser una URL absoluta: " + issuerUri);
			}
			if (tokenUse == null) {
				throw new IllegalArgumentException("COGNITO_TOKEN_USE debe ser «id» o «access»");
			}
			if (clientIds.isEmpty()) {
				throw new IllegalArgumentException(
						"COGNITO_CLIENT_IDS es obligatoria con la seguridad activa" + DISABLE_HINT);
			}
			if (requiredGroup == null || requiredGroup.isEmpty()) {
				throw new IllegalArgumentException("SECURITY_REQUIRED_GROUP no puede estar vacía");
			}
		}
	}

	/**
	 * Claves públicas del pool: Cognito las publica en {@code <emisor>/.well-known/jwks.json}.
	 */
	public URI jwkSetUri() {
		return URI.create(this.issuerUri + "/.well-known/jwks.json");
	}

	private static String normalizeIssuer(String issuerUri) {
		if (issuerUri == null || issuerUri.isBlank()) {
			return null;
		}
		String value = issuerUri.strip();
		while (value.endsWith("/")) {
			value = value.substring(0, value.length() - 1);
		}
		return value;
	}

	/**
	 * Tipo de token de Cognito: define el valor de {@code token_use} y el claim que identifica al app client.
	 */
	public enum TokenUse {

		/**
		 * ID token: el app client viaja en {@code aud}.
		 */
		ID("id", "aud"),

		/**
		 * Access token: el app client viaja en {@code client_id}.
		 */
		ACCESS("access", "client_id");

		private final String claimValue;

		private final String clientClaim;

		TokenUse(String claimValue, String clientClaim) {
			this.claimValue = claimValue;
			this.clientClaim = clientClaim;
		}

		public String claimValue() {
			return this.claimValue;
		}

		public String clientClaim() {
			return this.clientClaim;
		}

	}

}
