package app.hopps.bommel.repository;

import app.hopps.audit.domain.AuditAction;
import app.hopps.bankimport.domain.BankAccount;
import app.hopps.bommel.domain.Bommel;
import app.hopps.bommel.domain.TreeSearchBommel;
import app.hopps.document.audit.DocumentAuditor;
import app.hopps.document.domain.Document;
import app.hopps.document.domain.DocumentStatus;
import app.hopps.member.domain.Member;
import app.hopps.organization.domain.Organization;
import app.hopps.transaction.audit.TransactionAuditor;
import app.hopps.transaction.domain.Transaction;
import app.hopps.transaction.domain.TransactionStatus;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.InternalServerErrorException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@ApplicationScoped
public class BommelRepository implements PanacheRepository<Bommel> {
    public static final String BOMMEL_NOT_FOUND = "Bommel not found";

    @Inject
    TransactionAuditor transactionAuditor;

    @Inject
    DocumentAuditor documentAuditor;

    /**
     * The ids of the given bommels together with all of their descendants (recursively). Used to find every transaction
     * that sits "under" a set of bommels — e.g. those affected when a category group becomes mandatory for them.
     */
    public Set<Long> getSelfAndDescendantIds(Collection<Long> bommelIds) {
        Set<Long> result = new HashSet<>();
        if (bommelIds == null) {
            return result;
        }
        for (Long id : bommelIds) {
            if (id == null) {
                continue;
            }
            result.add(id);
            Bommel base = findById(id);
            if (base != null) {
                for (TreeSearchBommel descendant : getChildrenRecursive(base)) {
                    result.add(descendant.bommel().id);
                }
            }
        }
        return result;
    }

    /**
     * Clears the member as responsible person of every bommel of the organization, e.g. when they leave it. Bommels of
     * other organizations keep them.
     * <p>
     * The bommels are changed as entities instead of with a bulk update: a bulk update would bypass bommels already
     * loaded in this transaction (the organization's root bommel always is), and these would then still point to the
     * member, which fails when the member is deleted in the same transaction.
     */
    public void clearResponsibleMember(Member member, Organization organization) {
        Bommel root = organization.getRootBommel();
        if (root == null || root.id == null) {
            return;
        }
        Set<Long> bommelIds = getSelfAndDescendantIds(List.of(root.id));
        list("responsibleMember = ?1 and id in ?2", member, bommelIds)
                .forEach(bommel -> bommel.setResponsibleMember(null));
    }

    /**
     * Fetches the lineage of this bommel, so the path all the way to the root bommel. Does not include the base element
     * itself. Goes upwards towards the root element, i.e. the root element will always be the last.
     */
    public List<TreeSearchBommel> getParents(Bommel base) throws WebApplicationException {
        List<TreeSearchBommel> possibleCycleBommels = this.getEntityManager()
                .createNamedQuery("Bommel.GetParentsRecursive", TreeSearchBommel.class)
                .setParameter("startId", base.id)
                .getResultList();

        Optional<TreeSearchBommel> cycle = possibleCycleBommels.stream()
                .filter(TreeSearchBommel::cycleMark)
                .findAny();

        if (cycle.isPresent()) {
            throw new WebApplicationException("Cycle detected on bommel " + cycle.get());
        }

        return possibleCycleBommels;
    }

    public Organization getOrganization(Bommel base) throws WebApplicationException {
        if (base.getOrganization() != null) {
            return base.getOrganization();
        }

        Optional<TreeSearchBommel> root = getParents(base).stream()
                .filter(bommel -> bommel.bommel().getOrganization() != null)
                .findAny();

        if (root.isEmpty()) {
            throw new InternalServerErrorException("Bommel " + base.id + " does not have a root?!");
        }

        return root.get().bommel().getOrganization();
    }

    /**
     * Gets all children, recursively. The cyclePath of the returned record will be the id's from the base Bommel to the
     * found child, including the base id and its own id.
     *
     * @throws IllegalStateException
     *             when there has been a cycle
     */
    public List<TreeSearchBommel> getChildrenRecursive(Bommel base) throws IllegalStateException {
        List<TreeSearchBommel> possibleCycleBommels = this.getEntityManager()
                .createNamedQuery("Bommel.GetChildrenRecursive", TreeSearchBommel.class)
                .setParameter("startId", base.id)
                .getResultList();

        Optional<TreeSearchBommel> cycle = possibleCycleBommels.stream()
                .filter(TreeSearchBommel::cycleMark)
                .findAny();

        if (cycle.isPresent()) {
            throw new WebApplicationException("Cycle detected on bommel " + cycle.get());
        }

        return possibleCycleBommels;
    }

    /**
     * Loads a bommel that is to be assigned to something of the given organization (a transaction, a document). Bommels
     * of another organization are treated like unknown ones, so a stale or foreign id never links data across
     * organizations.
     *
     * @throws BadRequestException
     *             (400) if there is no such bommel in the organization
     */
    public Bommel findInOrganization(long bommelId, Organization organization) {
        Bommel bommel = findById(bommelId);
        if (bommel == null || !getOrganization(bommel).getId().equals(organization.getId())) {
            throw new BadRequestException("Bommel " + bommelId + " not found");
        }
        return bommel;
    }

    /**
     * Loads a bommel named by an id in the request path. A bommel of another organization is answered like one that
     * does not exist, so the answer never tells whether a foreign id exists.
     *
     * @param organization
     *            the organization of the request; null (no organization) finds nothing
     *
     * @throws NotFoundException
     *             (404) if there is no such bommel in the organization
     */
    public Bommel findInOrganizationOrNotFound(long bommelId, Organization organization) {
        Bommel bommel = findById(bommelId);
        if (bommel == null || organization == null
                || !getOrganization(bommel).getId().equals(organization.getId())) {
            throw bommelNotFound();
        }
        return bommel;
    }

    /** The 404 (text/plain {@value #BOMMEL_NOT_FOUND}) for a bommel that is unknown or of another organization. */
    public static NotFoundException bommelNotFound() {
        return new NotFoundException(Response.status(Response.Status.NOT_FOUND)
                .entity(BOMMEL_NOT_FOUND)
                .type(MediaType.TEXT_PLAIN)
                .build());
    }

    public Optional<Bommel> getRootBommel(long orgId) {
        return find("where organization.id = :org",
                Map.of("org", orgId))
                        .firstResultOptional();
    }

    /**
     * @param root
     *            This bommel will be used as the root bommel of its organization. The organization cannot be just an
     *            id, it needs to be a managed object.
     */
    @Transactional
    public Bommel createRoot(Bommel root) throws WebApplicationException {
        if (root.getParent() != null) {
            throw new WebApplicationException("Root bommel cannot have a parent", Response.Status.BAD_REQUEST);
        }

        if (root.getOrganization() == null) {
            throw new WebApplicationException("Root bommel needs to have an organization", Response.Status.BAD_REQUEST);
        }

        long rootNodeCount = count("organization", root.getOrganization());

        if (rootNodeCount != 0) {
            throw new WebApplicationException("Expected 0 root nodes in organization, found " + rootNodeCount,
                    Response.Status.CONFLICT);
        }

        persist(root);
        root.getOrganization().setRootBommel(root);

        return root;
    }

    /**
     * Inserts this bommel, linking it to the stored parent. This cannot create a root node, use
     * {@link BommelRepository#createRoot} for that.
     */
    @Transactional
    public Bommel insertBommel(Bommel child) throws WebApplicationException {
        if (child.getParent() == null) {
            throw new WebApplicationException("Bommel must have a parent", Response.Status.BAD_REQUEST);
        }
        if (child.getOrganization() != null) {
            throw new WebApplicationException("non-root Bommel cannot have an organization");
        }

        child.setPosition((int) count("parent", child.getParent()));

        if (!child.isPersistent()) {
            child.persist();
        }

        ensureNoCycleFromBommel(child);

        return child;
    }

    /**
     * Deletes a bommel, with {@code recursive} also its descendants. What referenced them is kept:
     * <ul>
     * <li>transactions lose their bommel and their category-group values; a confirmed one goes back to draft
     * (confirming needs a bommel), as when it is reopened: a receipt booked as only that transaction returns to review,
     * a split receipt stays confirmed</li>
     * <li>receipts lose their bommel</li>
     * <li>bank accounts, which always belong to a bommel, move to the parent of the deleted bommel</li>
     * </ul>
     * Category-group assignments of the deleted bommels go with them (on delete cascade).
     */
    @Transactional
    public void deleteBommel(Bommel bommel, boolean recursive) {
        if (!recursive && !bommel.getChildren().isEmpty()) {
            throw new WebApplicationException(
                    "Bommel has children, specify recursive=true to delete it and its children",
                    Response.Status.BAD_REQUEST);
        }

        Set<Long> ids = new HashSet<>();
        ids.add(bommel.id);
        if (recursive) {
            getChildrenRecursive(bommel).forEach(descendant -> ids.add(descendant.bommel().id));
        }

        for (Transaction transaction : getEntityManager()
                .createQuery("SELECT t FROM Transaction t WHERE t.bommel.id IN :ids", Transaction.class)
                .setParameter("ids", ids)
                .getResultList()) {
            transaction.setBommel(null);
            // Without a bommel no category group applies, so the values chosen for its groups go as well.
            transaction.replaceCategoryValues(Map.of());
            if (transaction.isConfirmed()) {
                reopen(transaction);
            }
        }
        getEntityManager()
                .createQuery("SELECT d FROM Document d WHERE d.bommel.id IN :ids", Document.class)
                .setParameter("ids", ids)
                .getResultList()
                .forEach(document -> document.setBommel(null));
        if (bommel.getParent() != null) {
            getEntityManager()
                    .createQuery("SELECT a FROM BankAccount a WHERE a.bommel.id IN :ids", BankAccount.class)
                    .setParameter("ids", ids)
                    .getResultList()
                    .forEach(account -> account.setBommel(bommel.getParent()));
        }

        // The parent's children cascade PERSIST: while that collection still holds the bommel, the flush would quietly
        // undo the removal. getChildren() loads the collection first if it is not loaded yet (one query), so the
        // bommel is taken out in every case, whether or not something earlier (e.g. the organization lookup) loaded it.
        if (bommel.getParent() != null && bommel.getParent().getChildren() != null) {
            bommel.getParent().getChildren().remove(bommel);
        }
        delete(bommel);
    }

    /** Sets a confirmed transaction back to draft, like reopening it does, including its single-transaction receipt. */
    private void reopen(Transaction transaction) {
        TransactionStatus before = transaction.getStatus();
        transaction.setStatus(TransactionStatus.DRAFT);
        transactionAuditor.statusChanged(transaction, before, AuditAction.REOPEN);

        Document document = transaction.getDocument();
        if (document != null && document.getTransactions().size() <= 1
                && document.getDocumentStatus() == DocumentStatus.CONFIRMED) {
            document.setDocumentStatus(DocumentStatus.ANALYZED);
            document.setReviewedBy(null);
            documentAuditor.reopened(document, DocumentStatus.CONFIRMED);
        }
    }

    /**
     * Moves the bommel underneath the destination and places it among its new siblings.
     *
     * @param position
     *            index among the siblings of the destination (without the bommel itself); null or too large puts it
     *            last
     */
    @Transactional
    public Bommel moveBommel(Bommel bommel, Bommel destination, Integer position) {
        if (getOrganization(bommel) != getOrganization(destination)) {
            throw new WebApplicationException("Cannot move bommel into another organization",
                    Response.Status.BAD_REQUEST);
        }

        if (bommel.getParent() == null) {
            throw new WebApplicationException("Cannot move the root bommel");
        }

        Bommel oldParent = bommel.getParent();

        persist(bommel);
        bommel.setParent(destination);
        ensureNoCycleFromBommel(bommel);

        List<Bommel> siblings = new ArrayList<>(
                list("parent = ?1 and id != ?2 order by position, id", destination, bommel.id));
        int index = position == null ? siblings.size() : Math.max(0, Math.min(position, siblings.size()));
        siblings.add(index, bommel);
        renumber(siblings);

        if (!oldParent.equals(destination)) {
            renumber(list("parent = ?1 and id != ?2 order by position, id", oldParent, bommel.id));
        }

        return bommel;
    }

    private void renumber(List<Bommel> siblings) {
        for (int i = 0; i < siblings.size(); i++) {
            siblings.get(i).setPosition(i);
        }
    }

    /**
     * Counts the number of edges (k) and vertices (n) in all trees, and uses the property n = k - 1 to ensure that no
     * illegal subtrees have separated and no cycles exist. This is expensive, especially with a large number of
     * bommels. We have exactly as many subtrees as we have root nodes with an organization attached (parent = null and
     * organization != null). If there's a root node without an organization, this means that it got created by
     * accident.
     */
    @Transactional
    public void ensureConsistency() throws WebApplicationException {
        var edgesCount = count("where parent is not null");
        var nodesCount = count();
        var roots = find("where organization is not null and parent is null").list();

        if ((nodesCount - roots.size()) != edgesCount) {
            throw new WebApplicationException(
                    "An illegal subtree has been created"
                            + " (nodes=" + nodesCount + ", roots=" + roots.size()
                            + ", edges=" + edgesCount + ")");
        }

        long reachableNodes = roots.size();
        for (Bommel treeRoot : roots) {
            reachableNodes += getChildrenRecursive(treeRoot).size();
        }

        if (reachableNodes != nodesCount) {
            throw new WebApplicationException("Could only reach "
                    + reachableNodes + "/" + nodesCount + " nodes, starting from root");
        }
    }

    /**
     * Ensures that, starting from child, there is no cycle in the graph. Uses getParents internally.
     */
    private void ensureNoCycleFromBommel(Bommel child) throws WebApplicationException {
        getParents(child);
    }
}
