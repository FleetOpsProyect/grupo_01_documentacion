/**
 * Seguridad del adaptador REST: validación del JWT de Amazon Cognito y autorización por grupo.
 *
 * <p><b>Rol:</b> el API Gateway (otra cuenta de AWS) ya valida el token con su Lambda authorizer y Caddy exige el
 * secreto {@code x-origin-secret}; esta capa vuelve a validar el token en el servicio (defensa en profundidad) y
 * exige el grupo requerido en {@code cognito:groups}. Se apaga con {@code SECURITY_ENABLED=false}.
 *
 * <p><b>Diagnóstico:</b> todo rechazo se registra con su motivo ({@link AuthFailureReason}) y los datos no sensibles
 * del token (emisor, app client, {@code token_use}, {@code kid}, vencimiento), nunca el token ni datos personales; se
 * cuenta en la métrica {@code fleetops.security.auth.failures}. Las peticiones autenticadas llevan {@code user_sub}
 * y {@code username} en el MDC. El nivel se ajusta con {@code SECURITY_LOG_LEVEL}.
 *
 * <p><b>Patrones:</b> Chain of Responsibility (cadenas de filtros) y Problem Details (RFC 9457).
 */
package co.edu.univalle.fleetops.document.service.infrastructure.adapter.in.rest.security;
