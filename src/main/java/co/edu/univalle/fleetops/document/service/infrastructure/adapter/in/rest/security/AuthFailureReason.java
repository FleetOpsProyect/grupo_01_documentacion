package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security;

import java.util.Locale;

import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jwt.JwtValidationException;

/**
 * Motivo de un rechazo de seguridad. Va en el log ({@code security.reason}) y en la métrica, nunca en la respuesta: al
 * cliente solo se le dice que el token falta o no es válido.
 */
public enum AuthFailureReason {

	/**
	 * No llegó la cabecera {@code Authorization}.
	 */
	MISSING_TOKEN,

	/**
	 * La cabecera {@code Authorization} no tiene la forma {@code Bearer <jwt>} ni es un JWT.
	 */
	MALFORMED_HEADER,

	/**
	 * El valor no se puede leer como JWT firmado.
	 */
	MALFORMED_TOKEN,

	/**
	 * La firma no corresponde a la clave del pool.
	 */
	BAD_SIGNATURE,

	/**
	 * El {@code kid} del token no está en el JWKS del pool: otro pool, o una clave que ya no existe.
	 */
	UNKNOWN_KID,

	/**
	 * Venció ({@code exp}) o no trae vencimiento.
	 */
	EXPIRED,

	/**
	 * Todavía no es válido ({@code nbf}).
	 */
	NOT_YET_VALID,

	/**
	 * El {@code iss} no es el pool configurado.
	 */
	ISSUER_MISMATCH,

	/**
	 * El {@code token_use} no es el configurado (por ejemplo, llega un access token y se espera un ID token).
	 */
	TOKEN_USE_MISMATCH,

	/**
	 * El app client ({@code aud} o {@code client_id}) no está entre los aceptados.
	 */
	CLIENT_MISMATCH,

	/**
	 * Token rechazado por otra causa.
	 */
	INVALID_TOKEN,

	/**
	 * Token válido, pero sin el grupo requerido en {@code cognito:groups}.
	 */
	MISSING_GROUP,

	/**
	 * No se pudo descargar el JWKS de Cognito (red, DNS, tiempo de espera): no es culpa del token.
	 */
	IDP_UNAVAILABLE;

	/**
	 * Clasifica una falla de autenticación. Los mensajes de firma y formato vienen de Spring Security y Nimbus.
	 */
	public static AuthFailureReason of(AuthenticationException exception) {
		if (exception instanceof AuthenticationServiceException) {
			return IDP_UNAVAILABLE;
		}
		if (CognitoBearerTokenResolver.MALFORMED_HEADER.equals(exception.getMessage())) {
			return MALFORMED_HEADER;
		}
		for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
			if (cause instanceof JwtValidationException validation) {
				return fromValidation(validation);
			}
		}
		if (exception instanceof InsufficientAuthenticationException) {
			return MISSING_TOKEN;
		}
		String message = String.valueOf(exception.getMessage()).toLowerCase(Locale.ROOT);
		if (message.contains("invalid signature")) {
			return BAD_SIGNATURE;
		}
		if (message.contains("matching key")) {
			return UNKNOWN_KID;
		}
		if (message.contains("malformed") || message.contains("serializ") || message.contains("decode")
				|| message.contains("parse")) {
			return MALFORMED_TOKEN;
		}
		return INVALID_TOKEN;
	}

	private static AuthFailureReason fromValidation(JwtValidationException validation) {
		for (OAuth2Error error : validation.getErrors()) {
			for (AuthFailureReason reason : values()) {
				if (reason.name().equals(error.getErrorCode())) {
					return reason;
				}
			}
		}
		return INVALID_TOKEN;
	}

}
