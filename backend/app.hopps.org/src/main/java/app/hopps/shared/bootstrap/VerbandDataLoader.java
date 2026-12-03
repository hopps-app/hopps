package app.hopps.shared.bootstrap;

import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;

import java.util.List;

/**
 * Loads associations (order=25, after the members and the owners {@link MemberDataLoader} assigns): their place in the
 * tree, the organizations that belong to them and their managers. An organization that belongs to an association has no
 * owners, as the association's managers act as its owners, so its owners become admins, as when the platform admin
 * attaches it. Only the dev data has associations; the sequences are set by {@link SequenceLoader}.
 */
@ApplicationScoped
public class VerbandDataLoader implements EntityDataLoader<TestdataConfig.VerbandData> {

    private static final int ORDER = 25;

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public String getName() {
        return "Verband";
    }

    @Override
    public void loadData(TestdataConfig config, EntityManager entityManager) {
        if (config.getVerbaende() == null || config.getVerbaende().isEmpty()) {
            Log.info("No associations to load");
            return;
        }

        Log.infof("Loading %d associations", config.getVerbaende().size());

        for (TestdataConfig.VerbandData verband : config.getVerbaende()) {
            entityManager.createNativeQuery("INSERT INTO verband (id, name, slug) VALUES (:id, :name, :slug)")
                    .setParameter("id", verband.getId())
                    .setParameter("name", verband.getName())
                    .setParameter("slug", verband.getSlug())
                    .executeUpdate();
            // Separately, as a null parameter would not be bound as a number.
            if (verband.getParentId() != null) {
                entityManager.createNativeQuery("UPDATE verband SET parent_id = :parentId WHERE id = :id")
                        .setParameter("parentId", verband.getParentId())
                        .setParameter("id", verband.getId())
                        .executeUpdate();
            }

            for (Long organizationId : orEmpty(verband.getOrganizationIds())) {
                entityManager.createNativeQuery("UPDATE organization SET verband_id = :verbandId WHERE id = :id")
                        .setParameter("verbandId", verband.getId())
                        .setParameter("id", organizationId)
                        .executeUpdate();
                entityManager.createNativeQuery("""
                        UPDATE Member_Verein SET role = 'ADMIN' WHERE organizations_id = :id AND role = 'OWNER'
                        """)
                        .setParameter("id", organizationId)
                        .executeUpdate();
            }

            for (Long memberId : orEmpty(verband.getManagerIds())) {
                entityManager.createNativeQuery("""
                        INSERT INTO verband_manager (id, verband_id, member_id, status)
                        VALUES (nextval('verband_manager_seq'), :verbandId, :memberId, 'ACTIVE')
                        """)
                        .setParameter("verbandId", verband.getId())
                        .setParameter("memberId", memberId)
                        .executeUpdate();
            }

            Log.debugf("Loaded association: %s (id=%d)", verband.getSlug(), verband.getId());
        }
    }

    private static List<Long> orEmpty(List<Long> ids) {
        return ids != null ? ids : List.of();
    }
}
