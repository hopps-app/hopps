package app.hopps.document.api;

import app.hopps.document.service.DocumentEventSubscriptions;
import app.hopps.shared.security.KeycloakPrincipals;
import app.hopps.shared.security.PlatformAdminAccess;
import app.hopps.shared.security.RequestedOrganization;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.websockets.next.HttpUpgradeCheck;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import io.vertx.core.Context;
import io.vertx.core.Vertx;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Optional;

/**
 * Decides, before the upgrade of {@link DocumentEventSocket}, which organization the connection acts in: the one of the
 * path prefix ({@code /v/{slug}/ws/documents}), else the member's default, as for any request. A login without a
 * member, or a prefix of an organization the member may not act in (or that does not exist), is rejected with 403. The
 * organization is kept in the connection's user data, see {@link DocumentEventSubscriptions#ORGANIZATION_ID}.
 * <p>
 * Authentication itself happens before, in the HTTP layer: the upgrade needs a valid token (401 otherwise).
 */
@ApplicationScoped
public class DocumentEventUpgradeCheck implements HttpUpgradeCheck {

    @Inject
    DocumentEventSubscriptions subscriptions;

    @Inject
    PlatformAdminAccess platformAdminAccess;

    @Override
    public boolean appliesTo(String endpointId) {
        return DocumentEventSocket.ENDPOINT_ID.equals(endpointId);
    }

    @Override
    public Uni<CheckResult> perform(HttpUpgradeContext context) {
        Optional<String> requestedSlug = RequestedOrganization.slugOf(context.httpRequest());
        return context.securityIdentity().chain(identity -> {
            if (identity == null || identity.isAnonymous()) {
                return CheckResult.rejectUpgrade(401);
            }
            return organizationOf(identity, requestedSlug).map(organization -> {
                if (organization.isEmpty()) {
                    return CheckResult.rejectUpgradeSync(403);
                }
                context.userData().put(DocumentEventSubscriptions.ORGANIZATION_ID, organization.get());
                return CheckResult.permitUpgradeSync();
            });
        });
    }

    /**
     * Looks the organization up in the database on a worker thread and continues on the request's event loop, where the
     * upgrade goes on.
     */
    private Uni<Optional<Long>> organizationOf(SecurityIdentity identity, Optional<String> requestedSlug) {
        String keycloakId = KeycloakPrincipals.keycloakId(identity.getPrincipal());
        boolean platformAdmin = platformAdminAccess.isPlatformAdmin(identity);
        Context vertxContext = Vertx.currentContext();
        if (vertxContext == null) {
            return Uni.createFrom()
                    .item(() -> subscriptions.organizationOf(keycloakId, requestedSlug, platformAdmin))
                    .runSubscriptionOn(Infrastructure.getDefaultWorkerPool());
        }
        return Uni.createFrom()
                .completionStage(() -> vertxContext
                        .executeBlocking(() -> subscriptions.organizationOf(keycloakId, requestedSlug, platformAdmin),
                                false)
                        .toCompletionStage());
    }
}
