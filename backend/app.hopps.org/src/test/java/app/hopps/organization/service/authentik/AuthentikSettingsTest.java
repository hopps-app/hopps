package app.hopps.organization.service.authentik;

import app.hopps.member.domain.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthentikSettingsTest {

    AuthentikSettings settings;

    @BeforeEach
    void setUp() {
        settings = new AuthentikSettings();
        settings.provider = "authentik";
        settings.provisioning = "managed";
        settings.apiToken = Optional.empty();
        settings.ownerGroup = Optional.of("hopps-owners");
        settings.adminGroup = Optional.of("hopps-admins");
        settings.treasurerGroup = Optional.of(" hopps-treasurers ");
        settings.viewerGroup = Optional.of("");
    }

    @Test
    void theStrongestMappedRoleCounts() {
        assertEquals(Optional.of(Role.OWNER), settings.roleFor(Set.of("hopps-treasurers", "hopps-owners", "other")));
        assertEquals(Optional.of(Role.ADMIN), settings.roleFor(List.of("hopps-admins", "hopps-treasurers")));
        assertEquals(Optional.of(Role.TREASURER), settings.roleFor(Set.of("hopps-treasurers")));
    }

    @Test
    void unmappedOrMissingGroupsGiveNoRole() {
        assertEquals(Optional.empty(), settings.roleFor(Set.of("staff", "")));
        assertEquals(Optional.empty(), settings.roleFor(Set.of()));
        assertEquals(Optional.empty(), settings.roleFor(null));
    }

    @Test
    void blankGroupsAreNotMapped() {
        assertEquals(List.of(Role.OWNER, Role.ADMIN, Role.TREASURER), List.copyOf(settings.roleGroups().keySet()));
        assertEquals("hopps-treasurers", settings.roleGroups().get(Role.TREASURER));
    }

    @Test
    void groupsOnlyCountWithAuthentik() {
        assertTrue(settings.hasRoleGroups());
        settings.provider = "keycloak";
        assertFalse(settings.hasRoleGroups());
    }

    @Test
    void onlyExternalProvisioningLeavesTheAccountsToTheOperator() {
        assertFalse(settings.isExternal());
        settings.provisioning = " External ";
        assertTrue(settings.isExternal());
        settings.provider = "keycloak";
        assertFalse(settings.isExternal());
    }

    @Test
    void aBlankTokenIsNoToken() {
        assertFalse(settings.hasApiToken());
        settings.apiToken = Optional.of(" ");
        assertFalse(settings.hasApiToken());
        settings.apiToken = Optional.of("secret");
        assertTrue(settings.hasApiToken());
    }
}
