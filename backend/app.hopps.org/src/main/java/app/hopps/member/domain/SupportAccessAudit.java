package app.hopps.member.domain;

import app.hopps.organization.domain.Organization;
import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A record that a platform admin opened an organization from the admin portal, to act in it through support access.
 * <p>
 * Like {@link ImpersonationAudit}, every field is a copy taken at the moment of the action rather than a relation, so
 * the record still says who opened what once the account or the organization is gone.
 * <p>
 * {@code AdminAccessLogRetention} deletes rows older than {@code hopps.retention.admin-access-log} (recommended 12
 * months), see ADR 0001 in {@code architecture/hopps/adr}.
 */
@Entity
@Table(name = "support_access_audit")
public class SupportAccessAudit extends PanacheEntity {

    /** Keycloak subject of the platform admin. */
    @Column(name = "actor_keycloak_id", nullable = false)
    public String actorKeycloakId;

    @Column(name = "actor_email")
    public String actorEmail;

    @Column(name = "organization_id", nullable = false)
    public Long organizationId;

    @Column(name = "organization_slug", nullable = false)
    public String organizationSlug;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    public static SupportAccessAudit of(String actorKeycloakId, String actorEmail, Organization organization,
            Instant createdAt) {
        SupportAccessAudit audit = new SupportAccessAudit();
        audit.actorKeycloakId = actorKeycloakId;
        audit.actorEmail = actorEmail;
        audit.organizationId = organization.getId();
        audit.organizationSlug = organization.getSlug();
        audit.createdAt = createdAt;
        return audit;
    }
}
