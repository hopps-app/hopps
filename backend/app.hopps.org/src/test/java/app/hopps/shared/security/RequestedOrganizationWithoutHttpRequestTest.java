package app.hopps.shared.security;

import app.hopps.shared.bootstrap.TestdataBootstrapper;
import io.quarkus.arc.Arc;
import io.quarkus.arc.ManagedContext;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Code that runs outside an HTTP request (a service called from a job, an event handler or a test) has no
 * {@value RequestedOrganization#PREFIX}{slug} path prefix to read: the requested organization is simply absent, and the
 * organization context falls back to the member's default instead of failing.
 */
@QuarkusTest
@TestSecurity(user = "emanuel_urban@domain.none")
@OidcSecurity(claims = @Claim(key = "sub", value = "00000000-0000-0000-0000-000000000002"))
class RequestedOrganizationWithoutHttpRequestTest {

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    RequestedOrganization requestedOrganization;

    @Inject
    OrganizationContext organizationContext;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();
    }

    @Test
    void slugIsEmptyWithoutHttpRequest() {
        inRequestContext(() -> assertEquals(Optional.empty(), requestedOrganization.slug()));
    }

    @Test
    void organizationContextFallsBackWithoutHttpRequest() {
        inRequestContext(() -> assertEquals("gruenes-herz-ev", organizationContext.getCurrentOrganization().getSlug()));
    }

    /** Runs the action in a request context, as a job or event handler would, but without any HTTP request. */
    private static void inRequestContext(Runnable action) {
        ManagedContext requestContext = Arc.container().requestContext();
        if (requestContext.isActive()) {
            action.run();
            return;
        }
        requestContext.activate();
        try {
            action.run();
        } finally {
            requestContext.terminate();
        }
    }
}
