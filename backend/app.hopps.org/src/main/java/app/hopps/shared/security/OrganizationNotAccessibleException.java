package app.hopps.shared.security;

import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/**
 * The request names an organization (path prefix {@value RequestedOrganization#PREFIX}{slug}) the caller may not act
 * in: either it does not exist, it is deleted, or the caller has no access to it. Both cases look the same on purpose,
 * so the answer does not reveal which slugs exist.
 * <p>
 * Always a 403 with the stable code {@link #CODE}, so clients can drop the stale selection and fall back to the default
 * organization.
 */
public class OrganizationNotAccessibleException extends ForbiddenException {

    public static final String CODE = "ORGANIZATION_NOT_ACCESSIBLE";

    public OrganizationNotAccessibleException(String slug) {
        super("Organization is not accessible: " + slug, Response.status(Response.Status.FORBIDDEN)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("code", CODE, "message", "Organization is not accessible"))
                .build());
    }
}
