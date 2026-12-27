package app.hopps.bommel.repository;

import app.hopps.shared.bootstrap.TestdataBootstrapper;
import io.agroal.api.AgroalDataSource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * V1.0.46 clears the responsible member of every bommel whose responsible member does not belong to the bommel's
 * organization: former members, and members of another organization stored before the body ids were checked.
 * <p>
 * The test migrates up to the version before, stores such rows next to valid ones and then runs the migration.
 */
@QuarkusTest
class ClearForeignResponsibleMembersMigrationTest {

    private static final String VERSION_BEFORE = "1.0.45";
    /** Hartlieb, member of gruenes-herz-ev (organization 2) only. */
    private static final long GRUENES_HERZ_MEMBER = 3;
    /** Herlind, member of kaeltekrieger (organization 3) only. */
    private static final long KAELTEKRIEGER_MEMBER = 9;

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    AgroalDataSource dataSource;

    @Test
    void clearsOnlyResponsibleMembersOutsideTheBommelsOrganization() throws SQLException {
        flyway.clean();
        Flyway.configure()
                .configuration(flyway.getConfiguration())
                .target(VERSION_BEFORE)
                .load()
                .migrate();
        testdataBootstrapper.loadTestdata();

        long gruenesHerzRoot = rootBommel("gruenes-herz-ev");
        long gruenesHerzChild = firstChild(gruenesHerzRoot);
        long gruenesHerzGrandchild = firstGrandchild(gruenesHerzRoot);
        long kaeltekriegerRoot = rootBommel("kaeltekrieger");
        long kaeltekriegerChild = firstChild(kaeltekriegerRoot);

        // Inconsistent: a kaeltekrieger member responsible for bommels of gruenes-herz-ev (root and a nested one).
        setResponsible(gruenesHerzRoot, KAELTEKRIEGER_MEMBER);
        setResponsible(gruenesHerzGrandchild, KAELTEKRIEGER_MEMBER);
        // Inconsistent: a gruenes-herz-ev member responsible for a kaeltekrieger bommel.
        setResponsible(kaeltekriegerChild, GRUENES_HERZ_MEMBER);
        // Consistent: members responsible within their own organization.
        setResponsible(gruenesHerzChild, GRUENES_HERZ_MEMBER);
        setResponsible(kaeltekriegerRoot, KAELTEKRIEGER_MEMBER);

        flyway.migrate();

        assertNull(responsibleMember(gruenesHerzRoot));
        assertNull(responsibleMember(gruenesHerzGrandchild));
        assertNull(responsibleMember(kaeltekriegerChild));
        assertEquals(GRUENES_HERZ_MEMBER, responsibleMember(gruenesHerzChild));
        assertEquals(KAELTEKRIEGER_MEMBER, responsibleMember(kaeltekriegerRoot));
    }

    private long rootBommel(String slug) throws SQLException {
        return queryLong("select rootbommel_id from organization where slug = ?", slug);
    }

    private long firstChild(long parentId) throws SQLException {
        return queryLong("select min(id) from bommel where parent_id = ?", parentId);
    }

    private long firstGrandchild(long rootId) throws SQLException {
        return queryLong("select min(b.id) from bommel b join bommel p on b.parent_id = p.id where p.parent_id = ?",
                rootId);
    }

    private void setResponsible(long bommelId, long memberId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection
                        .prepareStatement("update bommel set responsiblemember_id = ? where id = ?")) {
            statement.setLong(1, memberId);
            statement.setLong(2, bommelId);
            assertEquals(1, statement.executeUpdate());
        }
    }

    private Long responsibleMember(long bommelId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection
                        .prepareStatement("select responsiblemember_id from bommel where id = ?")) {
            statement.setLong(1, bommelId);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                long value = result.getLong(1);
                return result.wasNull() ? null : value;
            }
        }
    }

    private long queryLong(String sql, Object parameter) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, parameter);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getLong(1);
            }
        }
    }
}
