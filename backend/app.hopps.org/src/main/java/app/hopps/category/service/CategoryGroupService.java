package app.hopps.category.service;

import app.hopps.bommel.domain.Bommel;
import app.hopps.bommel.domain.TreeSearchBommel;
import app.hopps.bommel.repository.BommelRepository;
import app.hopps.category.api.dto.CategoryGroupReportRow;
import app.hopps.category.api.dto.CategoryValueEntry;
import app.hopps.category.domain.CategoryGroup;
import app.hopps.category.domain.CategoryGroupValue;
import app.hopps.category.domain.ExtensionRule;
import app.hopps.category.domain.PresetSource;
import app.hopps.category.repository.CategoryGroupRepository;
import app.hopps.category.repository.CategoryGroupValueRepository;
import app.hopps.document.domain.DocumentStatus;
import app.hopps.member.domain.Member;
import app.hopps.member.domain.Permission;
import app.hopps.shared.security.AccessService;
import app.hopps.transaction.domain.Transaction;
import app.hopps.transaction.domain.TransactionCategoryValue;
import app.hopps.transaction.domain.TransactionStatus;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.ws.rs.BadRequestException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Applicability, validation and the mandatory-group logic for category groups.
 * <p>
 * A group applies to a transaction's bommel B when at least one bommel assigned to the group is B or an ancestor of B.
 * Value validity is enforced on every save (an invalid value → 400); mandatory groups are enforced at confirm time (via
 * the transaction confirm blockers).
 */
@ApplicationScoped
public class CategoryGroupService {

    @Inject
    CategoryGroupRepository categoryGroupRepository;

    @Inject
    CategoryGroupValueRepository categoryGroupValueRepository;

    @Inject
    BommelRepository bommelRepository;

    @Inject
    EntityManager entityManager;

    @Inject
    AccessService accessService;

    /**
     * The groups that apply to the given bommel: those assigned to the bommel itself or to any of its ancestors. A null
     * bommel has no applicable groups (an empty assignment set means "no bommel").
     */
    public List<CategoryGroup> applicableGroups(Bommel bommel) {
        if (bommel == null) {
            return List.of();
        }
        Set<Long> ids = new HashSet<>();
        ids.add(bommel.id);
        for (TreeSearchBommel ancestor : bommelRepository.getParents(bommel)) {
            ids.add(ancestor.bommel().id);
        }
        return categoryGroupRepository.findApplicable(ids);
    }

    /**
     * Validates the provided (groupId → value) entries against the transaction's applicable groups and stores them.
     * Entries for non-applicable groups are discarded; an entry whose value cannot be booked (unknown, hidden or a
     * parent that only collects its children) makes the whole request fail with 400. A value the transaction already
     * carries is always accepted, so a booking stays saveable after its category was hidden or removed. Passing null
     * leaves the existing values untouched; an empty map clears them.
     */
    public void validateAndApply(Transaction transaction, Map<Long, String> categoryValues) {
        if (categoryValues == null) {
            return;
        }

        Map<Long, CategoryGroup> applicable = applicableGroups(transaction.getBommel()).stream()
                .collect(Collectors.toMap(CategoryGroup::getId, g -> g));

        Map<Long, String> current = new java.util.HashMap<>();
        for (TransactionCategoryValue existing : transaction.getCategoryValues()) {
            current.put(existing.getCategoryGroupId(), existing.getValue());
        }

        Map<Long, String> accepted = new java.util.HashMap<>();
        List<String> invalid = new ArrayList<>();
        for (Map.Entry<Long, String> entry : categoryValues.entrySet()) {
            Long groupId = entry.getKey();
            String value = entry.getValue();
            CategoryGroup group = applicable.get(groupId);
            if (group == null) {
                // not applicable to this transaction's bommel — silently discard
                continue;
            }
            if (value == null || value.isBlank()) {
                continue;
            }
            if (!value.equals(current.get(groupId)) && !categoryGroupValueRepository.isSelectable(groupId, value)) {
                invalid.add(group.getName());
                continue;
            }
            accepted.put(groupId, value);
        }

        if (!invalid.isEmpty()) {
            throw new BadRequestException(
                    "Invalid category value(s) for group(s): " + String.join(", ", invalid));
        }

        transaction.replaceCategoryValues(accepted);
    }

    /**
     * Appends the given entries to a group, in tree order. Values the group already has are left as they are, including
     * their settings. A parent that sits on the second level itself (only possible when a file meets an organization's
     * own structure) leaves the new value on the top level.
     *
     * @return the number of values added
     */
    public int addEntries(CategoryGroup group, List<CategoryValueEntry> entries) {
        List<CategoryValueEntry> ordered = CategoryValueTree.normalize(entries);
        if (ordered.isEmpty()) {
            return 0;
        }
        Map<String, CategoryGroupValue> byValue = new java.util.HashMap<>();
        for (CategoryGroupValue existing : group.getValues()) {
            byValue.put(existing.getValue(), existing);
        }
        int nextIndex = categoryGroupValueRepository.maxSortIndex(group.getId()) + 1;
        int added = 0;
        for (CategoryValueEntry entry : ordered) {
            if (byValue.containsKey(entry.value())) {
                continue;
            }
            CategoryGroupValue value = new CategoryGroupValue(group, entry.value(), nextIndex++);
            value.setBookable(entry.bookable());
            value.setHidden(entry.hidden());
            CategoryGroupValue parent = entry.parent() == null ? null : byValue.get(entry.parent());
            if (parent != null && parent.getParent() == null) {
                value.setParent(parent);
            }
            group.getValues().add(value);
            byValue.put(entry.value(), value);
            added++;
        }
        return added;
    }

    /**
     * The one place that decides whether a member may make a change to a category group, given what is preset in it.
     * Groups that are no preset, and whoever preset the group (for {@link PresetSource#OWNER}, a member with
     * {@link Permission#MANAGE_CATEGORY_PRESETS}; for {@link PresetSource#VERBAND}, nobody in the organization), may
     * change anything. Everyone else may hide values and add own ones within the group's {@link ExtensionRule}, but
     * never change the group itself or a preset value. Whether the member manages categories at all is the endpoint's
     * check.
     *
     * @param value
     *            the value the change is about, see {@link CategoryChange}; null for changes to the group
     *
     * @throws PresetLockedException
     *             (409) for a change to the group or to a preset value
     * @throws ExtensionNotAllowedException
     *             (409) for a place the extension rule does not allow, also when deleting a value would move its
     *             children to the top level
     */
    public void checkChange(CategoryGroup group, CategoryChange change, CategoryGroupValue value, Member member) {
        if (change == CategoryChange.CHANGE_PRESET) {
            if (group.getPresetSource() == PresetSource.VERBAND) {
                throw new PresetLockedException("This category group is preset by an association");
            }
            return;
        }
        if (!group.isPreset() || presets(group, member)) {
            return;
        }
        switch (change) {
            case HIDE_VALUE -> {
                // hiding applies to this organization only and is always possible
            }
            case RENAME_GROUP, CHANGE_REQUIRED, ASSIGN_BOMMELS, DELETE_GROUP ->
                    throw new PresetLockedException("Only whoever preset this category group can change or delete it");
            case CHANGE_BOOKABLE, MOVE_VALUE, RENAME_VALUE -> {
                if (value.isPreset()) {
                    throw new PresetLockedException("A preset category can be hidden, but not changed or moved");
                }
            }
            case DELETE_VALUE -> {
                if (value.isPreset() || categoryGroupValueRepository.count("parent.id = ?1 and preset = true",
                        value.getId()) > 0) {
                    throw new PresetLockedException("A preset category can be hidden, but not deleted");
                }
                if (categoryGroupValueRepository.count("parent.id", value.getId()) > 0) {
                    // its children would move to the top level
                    checkPlace(group.getExtensionRule(), true);
                }
            }
            case PLACE_VALUE -> checkPlace(group.getExtensionRule(), value == null);
            default -> throw new IllegalArgumentException("Unknown change " + change);
        }
    }

    /**
     * {@link #checkChange} for every value that the given entries would add to the group (see {@link #addEntries}):
     * each new value is placed under its parent, a new parent being an own value.
     */
    public void checkAdditions(CategoryGroup group, List<CategoryValueEntry> entries, Member member) {
        if (!group.isPreset() || presets(group, member)) {
            return;
        }
        Map<String, CategoryGroupValue> existing = new java.util.HashMap<>();
        for (CategoryGroupValue value : group.getValues()) {
            existing.put(value.getValue(), value);
        }
        for (CategoryValueEntry entry : CategoryValueTree.normalize(entries)) {
            if (existing.containsKey(entry.value())) {
                continue;
            }
            CategoryGroupValue parent = entry.parent() == null ? null : existing.get(entry.parent());
            // addEntries leaves a value under a second-level parent on the top level; a parent that is new itself is
            // checked as an entry of its own
            boolean topLevel = entry.parent() == null || (parent != null && parent.getParent() != null);
            checkPlace(group.getExtensionRule(), topLevel);
        }
    }

    /** Whether the member is who preset the group, and so not bound by what is preset in it. */
    private boolean presets(CategoryGroup group, Member member) {
        return group.getPresetSource() != PresetSource.VERBAND && member != null
                && accessService.permissions(member, group.getOrganization())
                        .contains(Permission.MANAGE_CATEGORY_PRESETS);
    }

    /**
     * Whether an own value may be put at a place: under {@link ExtensionRule#CHILDREN_ONLY} under any top-level value,
     * preset or own (that leaves the top level as it is), under {@link ExtensionRule#NONE} nowhere. Also decides what a
     * sub-association may add to an association's preset.
     *
     * @throws ExtensionNotAllowedException
     *             (409) if the rule does not allow it
     */
    public static void checkPlace(ExtensionRule rule, boolean topLevel) {
        boolean allowed = switch (rule) {
            case NONE -> false;
            case CHILDREN_ONLY -> !topLevel;
            case FREE -> true;
        };
        if (!allowed) {
            throw new ExtensionNotAllowedException(rule);
        }
    }

    /**
     * Names of the applicable, required groups for which the transaction has no value yet. Empty means the transaction
     * satisfies every mandatory group and may be confirmed.
     */
    public List<String> missingRequiredGroups(Transaction transaction) {
        List<CategoryGroup> applicable = applicableGroups(transaction.getBommel());
        Set<Long> presentGroupIds = transaction.getCategoryValues()
                .stream()
                .filter(v -> v.getValue() != null && !v.getValue().isBlank())
                .map(TransactionCategoryValue::getCategoryGroupId)
                .collect(Collectors.toSet());

        List<String> missing = new ArrayList<>();
        for (CategoryGroup group : applicable) {
            if (group.isRequired() && !presentGroupIds.contains(group.getId())) {
                missing.add(group.getName());
            }
        }
        return missing;
    }

    /**
     * Ids of already-confirmed transactions that would violate a group's mandatory-ness for the given pending state:
     * transactions on the assigned bommels (or any of their descendants) that have no value for the group. Empty when
     * the pending state is not required. A null groupId (group being created) means "every confirmed transaction under
     * the bommels", since none can have a value yet.
     */
    public List<Long> affectedConfirmedTransactionIds(boolean pendingRequired, Collection<Long> assignedBommelIds,
            Long groupId) {
        if (!pendingRequired || assignedBommelIds == null || assignedBommelIds.isEmpty()) {
            return List.of();
        }
        Set<Long> bommelIds = bommelRepository.getSelfAndDescendantIds(assignedBommelIds);
        if (bommelIds.isEmpty()) {
            return List.of();
        }

        if (groupId == null) {
            return entityManager
                    .createQuery("select t.id from Transaction t "
                            + "where t.status = :status and t.bommel.id in :bommelIds", Long.class)
                    .setParameter("status", TransactionStatus.CONFIRMED)
                    .setParameter("bommelIds", bommelIds)
                    .getResultList();
        }

        return entityManager
                .createQuery("select t.id from Transaction t "
                        + "where t.status = :status and t.bommel.id in :bommelIds "
                        + "and not exists (select 1 from TransactionCategoryValue tcv "
                        + "where tcv.transaction = t and tcv.categoryGroupId = :groupId "
                        + "and tcv.value is not null and tcv.value <> '')", Long.class)
                .setParameter("status", TransactionStatus.CONFIRMED)
                .setParameter("bommelIds", bommelIds)
                .setParameter("groupId", groupId)
                .getResultList();
    }

    /**
     * Resets the given transactions to DRAFT (and mirrors any linked confirmed document back to ANALYZED) so a
     * now-mandatory category value can be added. Uses bulk updates; returns the number of transactions reopened.
     */
    public int reopenTransactions(Collection<Long> transactionIds) {
        if (transactionIds == null || transactionIds.isEmpty()) {
            return 0;
        }
        entityManager
                .createQuery("update Document d set d.documentStatus = :analyzed "
                        + "where d.documentStatus = :confirmed and d.id in "
                        + "(select t.document.id from Transaction t where t.id in :ids and t.document is not null)")
                .setParameter("analyzed", DocumentStatus.ANALYZED)
                .setParameter("confirmed", DocumentStatus.CONFIRMED)
                .setParameter("ids", transactionIds)
                .executeUpdate();
        return entityManager
                .createQuery("update Transaction t set t.status = :draft where t.id in :ids")
                .setParameter("draft", TransactionStatus.DRAFT)
                .setParameter("ids", transactionIds)
                .executeUpdate();
    }

    /**
     * Gives a value another name. Transactions store the name as text, so draft transactions that carry it are changed
     * along; confirmed ones cannot be, and then the value keeps its name.
     *
     * @throws ValueExistsException
     *             (409) if the group already has a value with that name
     * @throws ValueInConfirmedBookingsException
     *             (409) if a confirmed transaction carries the value
     */
    public void renameValue(CategoryGroup group, CategoryGroupValue value, String newName) {
        if (categoryGroupValueRepository.count("categoryGroup.id = ?1 and value = ?2", group.getId(), newName) > 0) {
            throw new ValueExistsException(newName);
        }
        long confirmed = entityManager
                .createQuery("select count(tcv) from TransactionCategoryValue tcv join tcv.transaction t "
                        + "where tcv.categoryGroupId = :groupId and tcv.value = :value and t.status = :confirmed",
                        Long.class)
                .setParameter("groupId", group.getId())
                .setParameter("value", value.getValue())
                .setParameter("confirmed", TransactionStatus.CONFIRMED)
                .getSingleResult();
        if (confirmed > 0) {
            throw new ValueInConfirmedBookingsException(confirmed);
        }
        entityManager
                .createQuery("update TransactionCategoryValue tcv set tcv.value = :newName "
                        + "where tcv.categoryGroupId = :groupId and tcv.value = :oldName")
                .setParameter("newName", newName)
                .setParameter("groupId", group.getId())
                .setParameter("oldName", value.getValue())
                .executeUpdate();
        value.setValue(newName);
    }

    /** How many transactions (draft or confirmed) currently carry a value for this group. */
    public long countLinkedTransactions(Long groupId) {
        return entityManager
                .createQuery("select count(tcv) from TransactionCategoryValue tcv where tcv.categoryGroupId = :groupId",
                        Long.class)
                .setParameter("groupId", groupId)
                .getSingleResult();
    }

    /** Removes this group's value from every transaction that carries it. Returns the number of rows removed. */
    public int deleteLinkedValues(Long groupId) {
        return entityManager
                .createQuery("delete from TransactionCategoryValue tcv where tcv.categoryGroupId = :groupId")
                .setParameter("groupId", groupId)
                .executeUpdate();
    }

    /**
     * Aggregates transaction totals grouped by the recorded values of one category group, within an optional
     * transaction-date range. Each returned row is {@code [String value, BigDecimal income, BigDecimal expense,
     * Long count]}: income is the sum of positive transaction totals, expense the magnitude of negative totals (both
     * non-negative), count the number of transactions carrying that value. Rows are ordered by value. Scoping to the
     * organization is implicit — a group id is unique to its organization, so only that org's transactions carry it.
     *
     * @param startDate
     *            inclusive lower bound on the transaction time, or null for no lower bound
     * @param endDate
     *            exclusive upper bound on the transaction time (caller passes start-of-next-day), or null
     * @param bommelIds
     *            restrict to transactions on these bommels (OR); null/empty for no bommel restriction
     */
    public List<Object[]> valueSumsForReport(Long groupId, java.time.Instant startDate, java.time.Instant endDate,
            Collection<Long> bommelIds) {
        boolean hasBommels = bommelIds != null && !bommelIds.isEmpty();
        StringBuilder jpql = new StringBuilder(
                "select tcv.value, "
                        + "coalesce(sum(case when t.total > 0 then t.total else 0 end), 0), "
                        + "coalesce(sum(case when t.total < 0 then -t.total else 0 end), 0), "
                        + "count(t.id) "
                        + "from TransactionCategoryValue tcv join tcv.transaction t "
                        + "where tcv.categoryGroupId = :groupId "
                        + "and tcv.value is not null and tcv.value <> ''");
        if (startDate != null) {
            jpql.append(" and t.transactionTime >= :startDate");
        }
        if (endDate != null) {
            jpql.append(" and t.transactionTime <= :endDate");
        }
        if (hasBommels) {
            jpql.append(" and t.bommel.id in :bommelIds");
        }
        jpql.append(" group by tcv.value order by tcv.value");

        var query = entityManager.createQuery(jpql.toString(), Object[].class)
                .setParameter("groupId", groupId);
        if (startDate != null) {
            query.setParameter("startDate", startDate);
        }
        if (endDate != null) {
            query.setParameter("endDate", endDate);
        }
        if (hasBommels) {
            query.setParameter("bommelIds", bommelIds);
        }
        return query.getResultList();
    }

    /**
     * Builds the report's rows from the per-value sums of {@link #valueSumsForReport}: a value with a parent becomes a
     * child row of it, and a parent row sums up its children plus what was booked on it directly (kept as a child row
     * marked {@code direct}). A value that no longer exists in the group has no known parent and stays on the top
     * level. Rows are ordered by value.
     *
     * @param sums
     *            the rows of {@link #valueSumsForReport}
     * @param parents
     *            the parent per child value, see {@code CategoryGroupValueRepository#parentsByValue}
     */
    public static List<CategoryGroupReportRow> reportRows(List<Object[]> sums, Map<String, String> parents) {
        Map<String, CategoryGroupReportRow> direct = new TreeMap<>();
        Map<String, List<CategoryGroupReportRow>> children = new TreeMap<>();
        for (Object[] sum : sums) {
            String value = (String) sum[0];
            CategoryGroupReportRow row = new CategoryGroupReportRow(value, ((Number) sum[3]).longValue(),
                    (BigDecimal) sum[1], (BigDecimal) sum[2], false, List.of());
            String parent = parents.get(value);
            if (parent == null) {
                direct.put(value, row);
            } else {
                children.computeIfAbsent(parent, k -> new ArrayList<>()).add(row);
            }
        }

        Set<String> topLevel = new TreeSet<>(direct.keySet());
        topLevel.addAll(children.keySet());

        List<CategoryGroupReportRow> rows = new ArrayList<>();
        for (String value : topLevel) {
            CategoryGroupReportRow own = direct.get(value);
            List<CategoryGroupReportRow> kids = children.get(value);
            if (kids == null) {
                rows.add(own);
                continue;
            }
            List<CategoryGroupReportRow> parts = new ArrayList<>();
            if (own != null) {
                parts.add(new CategoryGroupReportRow(value, own.count(), own.income(), own.expense(), true, List.of()));
            }
            parts.addAll(kids);
            long count = 0;
            BigDecimal income = BigDecimal.ZERO;
            BigDecimal expense = BigDecimal.ZERO;
            for (CategoryGroupReportRow part : parts) {
                count += part.count();
                income = income.add(part.income());
                expense = expense.add(part.expense());
            }
            rows.add(new CategoryGroupReportRow(value, count, income, expense, false, parts));
        }
        return rows;
    }
}
