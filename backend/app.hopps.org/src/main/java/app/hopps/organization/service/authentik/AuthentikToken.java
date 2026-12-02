package app.hopps.organization.service.authentik;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * The fields of Authentik's {@code Token} object that hopps needs. {@code identifier} addresses the token in further
 * API calls; {@code intent} tells a set-password or recovery link ({@code verification}, {@code recovery}) apart from
 * tokens the person uses themselves ({@code api}, {@code app_password}).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AuthentikToken(String identifier, String intent) {
}
