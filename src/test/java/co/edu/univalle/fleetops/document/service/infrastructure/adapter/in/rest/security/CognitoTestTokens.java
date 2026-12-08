package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;

/**
 * Tokens con la forma de los de Cognito (cabecera sin {@code typ}, {@code cognito:groups}, {@code token_use}), firmados
 * con una clave RSA local, y un JWKS servido por HTTP en un puerto libre: las pruebas recorren el mismo camino que en
 * producción (descarga del JWKS, firma y claims) sin llamar a AWS.
 */
final class CognitoTestTokens {

	static final String POOL_PATH = "/us-east-1_TEST";

	static final String CLIENT_ID = "test-app-client";

	static final String KID = "test-kid";

	static final String EMAIL = "persona@fleetops.test";

	private final RSAKey key;

	private final HttpServer server;

	private CognitoTestTokens(RSAKey key, HttpServer server) {
		this.key = key;
		this.server = server;
	}

	/**
	 * Genera la clave y publica su JWKS en {@code http://localhost:<puerto>/us-east-1_TEST/.well-known/jwks.json}.
	 */
	static CognitoTestTokens start() {
		try {
			RSAKey key = newKey(KID);
			byte[] jwks = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
			HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
			server.createContext(POOL_PATH + "/.well-known/jwks.json", exchange -> {
				exchange.getResponseHeaders().add("Content-Type", "application/json");
				exchange.sendResponseHeaders(200, jwks.length);
				try (OutputStream body = exchange.getResponseBody()) {
					body.write(jwks);
				}
			});
			server.start();
			return new CognitoTestTokens(key, server);
		}
		catch (IOException ex) {
			throw new IllegalStateException("No se pudo iniciar el JWKS de prueba", ex);
		}
	}

	static RSAKey newKey(String kid) {
		try {
			return new RSAKeyGenerator(2048).keyID(kid).generate();
		}
		catch (JOSEException ex) {
			throw new IllegalStateException(ex);
		}
	}

	String issuer() {
		return "http://localhost:" + this.server.getAddress().getPort() + POOL_PATH;
	}

	void stop() {
		this.server.stop(0);
	}

	/**
	 * Claims de un ID token válido de Cognito con los grupos dados.
	 */
	Map<String, Object> idToken(List<String> groups) {
		Instant now = Instant.now();
		Map<String, Object> claims = new LinkedHashMap<>();
		claims.put("sub", "04381468-a081-70e7-9376-73a9dcf8f36d");
		if (groups != null) {
			claims.put("cognito:groups", groups);
		}
		claims.put("iss", issuer());
		claims.put("cognito:username", "admin1");
		claims.put("aud", CLIENT_ID);
		claims.put("token_use", "id");
		claims.put("email", EMAIL);
		claims.put("iat", now);
		claims.put("exp", now.plus(Duration.ofHours(1)));
		return claims;
	}

	String sign(Map<String, Object> claims) {
		return sign(this.key, claims);
	}

	static String sign(RSAKey signingKey, Map<String, Object> claims) {
		JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder();
		claims.forEach((name, value) -> builder.claim(name,
				(value instanceof Instant instant) ? Date.from(instant) : value));
		SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKey.getKeyID()).build(),
				builder.build());
		try {
			jwt.sign(new RSASSASigner(signingKey));
		}
		catch (JOSEException ex) {
			throw new IllegalStateException(ex);
		}
		return jwt.serialize();
	}

}
