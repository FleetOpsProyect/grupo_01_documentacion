package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import co.edu.univalle.fleetops.document.service.infrastructure.config.ApiSecurityProperties;
import co.edu.univalle.fleetops.document.service.infrastructure.config.ApiSecurityProperties.TokenUse;

/**
 * Valida los claims de un JWT de Cognito ya verificado en firma, como indica la guía de AWS «Verifying JSON web
 * tokens»: vencimiento, emisor, {@code token_use} y app client ({@code aud} en el ID token, {@code client_id} en el
 * access token). Cada error lleva como código su {@link AuthFailureReason}, para que el log diga exactamente qué falló.
 */
public final class CognitoJwtValidator implements OAuth2TokenValidator<Jwt> {

	/**
	 * Tolerancia ante relojes desfasados entre Cognito y la EC2.
	 */
	static final Duration CLOCK_SKEW = Duration.ofSeconds(60);

	private final String issuer;

	private final TokenUse tokenUse;

	private final Set<String> clientIds;

	private final Clock clock;

	public CognitoJwtValidator(ApiSecurityProperties properties, Clock clock) {
		this.issuer = properties.issuerUri();
		this.tokenUse = properties.tokenUse();
		this.clientIds = Set.copyOf(properties.clientIds());
		this.clock = clock;
	}

	@Override
	public OAuth2TokenValidatorResult validate(Jwt jwt) {
		List<OAuth2Error> errors = new ArrayList<>();
		Instant now = this.clock.instant();
		Instant expiresAt = jwt.getExpiresAt();
		if (expiresAt == null) {
			errors.add(error(AuthFailureReason.EXPIRED, "El token no trae exp"));
		}
		else if (now.isAfter(expiresAt.plus(CLOCK_SKEW))) {
			errors.add(error(AuthFailureReason.EXPIRED, "El token venció en " + expiresAt));
		}
		Instant notBefore = jwt.getNotBefore();
		if (notBefore != null && now.plus(CLOCK_SKEW).isBefore(notBefore)) {
			errors.add(error(AuthFailureReason.NOT_YET_VALID, "El token es válido desde " + notBefore));
		}
		if (!this.issuer.equals(jwt.getClaimAsString("iss"))) {
			errors.add(error(AuthFailureReason.ISSUER_MISMATCH, "El iss no es el pool configurado"));
		}
		if (!this.tokenUse.claimValue().equals(jwt.getClaimAsString("token_use"))) {
			errors.add(error(AuthFailureReason.TOKEN_USE_MISMATCH,
					"Se esperaba token_use=" + this.tokenUse.claimValue()));
		}
		if (!hasAcceptedClient(jwt)) {
			errors.add(error(AuthFailureReason.CLIENT_MISMATCH,
					"El " + this.tokenUse.clientClaim() + " no es un app client aceptado"));
		}
		return errors.isEmpty() ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(errors);
	}

	private boolean hasAcceptedClient(Jwt jwt) {
		if (this.tokenUse == TokenUse.ID) {
			List<String> audience = jwt.getAudience();
			return audience != null && audience.stream().anyMatch(this.clientIds::contains);
		}
		return this.clientIds.contains(jwt.getClaimAsString("client_id"));
	}

	private static OAuth2Error error(AuthFailureReason reason, String description) {
		return new OAuth2Error(reason.name(), description, null);
	}

}
