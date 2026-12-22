package app.hopps.organization.authentik;

import io.quarkus.test.junit.QuarkusTestProfile;

import java.util.Map;

/**
 * A single-tenant installation on an Authentik whose accounts the operator manages: hopps creates and deletes none,
 * links logins to invitations by email and gives roles by Authentik group.
 */
public class ExternalAuthentikProfile implements QuarkusTestProfile {

    public static final String OWNER_GROUP = "hopps-owners";
    public static final String TREASURER_GROUP = "hopps-treasurers";
    public static final String VIEWER_GROUP = "hopps-readers";

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of(
                "hopps.tenancy.mode", "single",
                "app.hopps.testdata.enabled", "false",
                "app.hopps.org.auth.provider", "authentik",
                "app.hopps.org.auth.authentik.provisioning", "external",
                "app.hopps.org.auth.authentik.role-groups.owner", OWNER_GROUP,
                "app.hopps.org.auth.authentik.role-groups.treasurer", TREASURER_GROUP,
                "app.hopps.org.auth.authentik.role-groups.viewer", VIEWER_GROUP);
    }
}
