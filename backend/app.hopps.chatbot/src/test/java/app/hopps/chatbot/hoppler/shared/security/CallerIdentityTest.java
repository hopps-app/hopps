package app.hopps.chatbot.hoppler.shared.security;

import io.quarkus.security.identity.SecurityIdentity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CallerIdentityTest {

    @Test
    void anonymousWhenThereIsNoIdentity() {
        CallerIdentity caller = CallerIdentity.from(null);

        assertFalse(caller.isAuthenticated());
        assertFalse(caller.isAdmin());
        assertNull(caller.sub());
    }

    @Test
    void anonymousWhenIdentityIsAnonymous() {
        SecurityIdentity identity = Mockito.mock(SecurityIdentity.class);
        Mockito.when(identity.isAnonymous()).thenReturn(true);

        assertFalse(CallerIdentity.from(identity).isAuthenticated());
    }

    @Test
    void takesSubjectEmailNameAndRolesFromTheToken() {
        JsonWebToken token = Mockito.mock(JsonWebToken.class);
        Mockito.when(token.getSubject()).thenReturn("user-1");
        Mockito.when(token.getClaim("email")).thenReturn("anna@example.org");
        Mockito.when(token.getClaim("name")).thenReturn("Anna Beispiel");
        SecurityIdentity identity = Mockito.mock(SecurityIdentity.class);
        Mockito.when(identity.isAnonymous()).thenReturn(false);
        Mockito.when(identity.getPrincipal()).thenReturn(token);
        Mockito.when(identity.getRoles()).thenReturn(Set.of("admin", "member"));

        CallerIdentity caller = CallerIdentity.from(identity);

        assertTrue(caller.isAuthenticated());
        assertTrue(caller.isAdmin());
        assertEquals("user-1", caller.sub());
        assertEquals("anna@example.org", caller.email());
        assertEquals("Anna Beispiel", caller.name());
    }
}
