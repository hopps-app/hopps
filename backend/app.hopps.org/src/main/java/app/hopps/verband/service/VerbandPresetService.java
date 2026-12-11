package app.hopps.verband.service;

import app.hopps.category.api.dto.CategoryGroupExport;
import app.hopps.category.api.dto.CategoryValueEntry;
import app.hopps.category.domain.CategoryGroup;
import app.hopps.category.domain.CategoryGroupValue;
import app.hopps.category.domain.ExtensionRule;
import app.hopps.category.domain.PresetSource;
import app.hopps.category.repository.CategoryGroupRepository;
import app.hopps.category.repository.CategoryGroupValueRepository;
import app.hopps.category.service.CategoryGroupService;
import app.hopps.category.service.CategoryValueTree;
import app.hopps.category.service.PresetLockedException;
import app.hopps.member.domain.Member;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.transaction.domain.TransactionStatus;
import app.hopps.verband.api.dto.VerbandCategoryGroupCreateRequest;
import app.hopps.verband.api.dto.VerbandCategoryGroupImportRequest;
import app.hopps.verband.api.dto.VerbandCategoryGroupImportResponse;
import app.hopps.verband.api.dto.VerbandCategoryGroupResponse;
import app.hopps.verband.api.dto.VerbandCategoryGroupUpdateRequest;
import app.hopps.verband.api.dto.VerbandCategoryImpactRequest;
import app.hopps.verband.api.dto.VerbandCategoryImpactResponse;
import app.hopps.verband.api.dto.VerbandCategoryValueResponse;
import app.hopps.verband.api.dto.VerbandCategoryValueUpdateRequest;
import app.hopps.verband.api.dto.VerbandCategoryValuesRequest;
import app.hopps.verband.api.dto.VerbandRef;
import app.hopps.verband.domain.Verband;
import app.hopps.verband.domain.VerbandCategoryGroup;
import app.hopps.verband.domain.VerbandCategoryValue;
import app.hopps.verband.repository.VerbandCategoryGroupRepository;
import app.hopps.verband.repository.VerbandCategoryValueRepository;
import app.hopps.verband.repository.VerbandRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Category groups an association presets for every organization below it, and how they get there.
 * <p>
 * The association keeps each group as a template ({@link VerbandCategoryGroup}); every organization below holds a copy
 * as a {@link CategoryGroup} with preset source {@link PresetSource#VERBAND}, linked by the template's source key,
 * whose values point at the template values they were copied from. Nobody changes a copy in the organization beyond
 * hiding its values and adding own ones within the rule ({@link CategoryGroupService#checkChange}); every change to a
 * template is synced into all copies at once ({@link #sync}), and an organization that joins, leaves or moves takes
 * them over or lets them go ({@link #reconcile}). A sync never touches a transaction: transactions store their values
 * as text.
 * <p>
 * Sub-associations see the templates of the associations above them. They may add values within the template's rule
 * (those go to the organizations below them only) and set a stricter rule for those organizations; everything else from
 * above is locked for them.
 * <p>
 * <b>Atomic and serialized:</b> a change and its sync over all organizations below (some dozens) run synchronously in
 * the one transaction of the request, so a failure anywhere rolls back all of it. Every change to a template first
 * locks the rows of the acting association and of all associations above it (among them the template's own); an
 * organization joining or leaving locks the rows of all associations above it, an association moving those of its old
 * and new place and everything below it. All row locks are taken in one go in the order of the ids. So a change and a
 * joining or leaving organization never miss each other, and two changes never interleave.
 * <p>
 * <b>Lock order</b>, the same in every path (template changes here; {@link VerbandService#createOrganization};
 * {@link VerbandAdminService#attach}, {@link VerbandAdminService#detach} and {@link VerbandAdminService#update}):
 * <ol>
 * <li>the hierarchy lock: shared ({@link VerbandRepository#lockHierarchyShared}) for everything that reads the
 * associations above one, exclusive ({@link VerbandRepository#lockHierarchy}) for a move; taken before any path is
 * read, so the path cannot change underneath;</li>
 * <li>the association rows, all at once in the order of their ids ({@link VerbandRepository#lockAll},
 * {@code for no key update});</li>
 * <li>organization rows, where needed (attach, detach); and only then anything inserted that references an
 * association.</li>
 * </ol>
 */
@ApplicationScoped
public class VerbandPresetService {

    private static final Logger LOG = LoggerFactory.getLogger(VerbandPresetService.class);

    /** Added to the name of an organization's own group that meets a preset of the same name. */
    static final String OLD_SUFFIX = " (alt)";

    @Inject
    VerbandService verbandService;

    @Inject
    VerbandRepository verbandRepository;

    @Inject
    VerbandCategoryGroupRepository groupRepository;

    @Inject
    VerbandCategoryValueRepository valueRepository;

    @Inject
    CategoryGroupRepository categoryGroupRepository;

    @Inject
    CategoryGroupValueRepository categoryGroupValueRepository;

    @Inject
    CategoryGroupService categoryGroupService;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    EntityManager entityManager;

    // ── reading ─────────────────────────────────────────────────────────────────────────────────────────────────

    /**
     * The presets of the association and of the associations above it, each with the values that apply below it.
     *
     * @throws NotFoundException
     *             if the member does not manage the association, or it does not exist
     */
    @Transactional
    public List<VerbandCategoryGroupResponse> list(Member member, String slug) {
        Verband verband = verbandService.requireManaged(member, slug);
        List<Long> path = path(verband);
        return groupRepository.listOf(path).stream().map(group -> view(group, verband, path)).toList();
    }

    /**
     * How many confirmed transactions in the organizations below the association would be reset to draft if the preset
     * became mandatory, and in how many organizations.
     *
     * @throws NotFoundException
     *             if the member does not manage the association, or the preset does not apply there
     */
    @Transactional
    public VerbandCategoryImpactResponse impact(Member member, String slug, long id,
            VerbandCategoryImpactRequest request) {
        Verband verband = verbandService.requireManaged(member, slug);
        VerbandCategoryGroup group = requireVisible(id, path(verband));
        if (!request.required()) {
            return new VerbandCategoryImpactResponse(0, 0);
        }
        Map<Long, List<Long>> affected = affected(group.getSourceKey(),
                verbandRepository.subtree(verband.getId()).keySet());
        return new VerbandCategoryImpactResponse(count(affected), affected.size());
    }

    // ── changing ────────────────────────────────────────────────────────────────────────────────────────────────

    /**
     * Creates a preset and copies it into every organization below the association. An organization's own group of the
     * same name stays as it is, with {@value #OLD_SUFFIX} added to its name.
     *
     * @throws NotFoundException
     *             if the member does not manage the association
     * @throws PresetConflictException
     *             if a preset of the same name applies above or below the association
     * @throws ReopenConfirmationRequiredException
     *             if the group is mandatory, confirmed transactions have no value for it, and the request does not
     *             confirm resetting them to draft
     */
    @Transactional
    public VerbandCategoryGroupResponse create(Member member, String slug, VerbandCategoryGroupCreateRequest request) {
        verbandRepository.lockHierarchyShared();
        Verband verband = verbandService.requireManaged(member, slug);
        List<Long> path = path(verband);
        verbandRepository.lockAll(path);
        VerbandCategoryGroup group = createPreset(verband, request.name().trim(), request.required(),
                request.extensionRule(), request.values(), request.confirmReopen());
        LOG.info("Member {} created category preset {} in association {}", member.id, group.getId(), slug);
        return view(group, verband, path);
    }

    /**
     * Brings an export file of a category group into the association. If the file comes from a preset that applies to
     * the association (its own or one from above; the copies in the organizations carry the preset's source key), the
     * categories missing there are added, within the rule from above for a preset from above; existing categories and
     * the preset's settings stay as they are. Otherwise a new preset is created from the file, like {@link #create}.
     * Whether a category is hidden is not part of a preset and is ignored.
     *
     * @throws NotFoundException
     *             if the member does not manage the association
     * @throws BadRequestException
     *             if the file has an unsupported format version, no name, or categories nested deeper than two levels
     * @throws PresetConflictException
     *             see {@link #create} and {@link #addValues}
     * @throws app.hopps.category.service.ExtensionNotAllowedException
     *             if the rule from above does not allow the new categories of a preset from above
     * @throws ReopenConfirmationRequiredException
     *             see {@link #create}
     */
    @Transactional
    public VerbandCategoryGroupImportResponse importPreset(Member member, String slug,
            VerbandCategoryGroupImportRequest request) {
        CategoryGroupExport file = request.file();
        if (file.formatVersion() != CategoryGroupExport.FORMAT_VERSION) {
            throw new BadRequestException("Unsupported file format version: " + file.formatVersion());
        }
        if (file.name() == null || file.name().isBlank()) {
            throw new BadRequestException("The file has no group name");
        }
        List<CategoryValueEntry> entries = CategoryValueTree.normalize(trimmed(file.values()));

        verbandRepository.lockHierarchyShared();
        Verband verband = verbandService.requireManaged(member, slug);
        List<Long> path = path(verband);
        String sourceKey = file.sourceKey() == null ? "" : file.sourceKey().trim();
        VerbandCategoryGroup existing = sourceKey.isEmpty() ? null
                : groupRepository.findBySourceKey(sourceKey)
                        .filter(g -> path.contains(g.getVerband().getId()))
                        .orElse(null);

        if (existing == null) {
            verbandRepository.lockAll(path);
            VerbandCategoryGroup group = createPreset(verband, file.name().trim(), file.required(),
                    request.extensionRule(), entries, request.confirmReopen());
            LOG.info("Member {} imported category preset {} in association {}", member.id, group.getId(), slug);
            VerbandCategoryGroupResponse view = view(group, verband, path);
            return new VerbandCategoryGroupImportResponse(view, true, view.values().size());
        }

        VerbandCategoryGroup group = lockVisible(existing.getId(), path);
        int before = view(group, verband, path).values().size();
        Set<Long> pathIds = Set.copyOf(path);
        List<VerbandCategoryValue> all = valueRepository.listOf(group.getId());
        Set<Long> revived = new HashSet<>();

        List<String> topLevel = entries.stream()
                .filter(e -> e.parent() == null)
                .map(CategoryValueEntry::value)
                .toList();
        List<VerbandCategoryValue> created = new ArrayList<>(add(verband, path, group, all, null, topLevel, revived));
        Map<String, List<String>> children = new LinkedHashMap<>();
        for (CategoryValueEntry entry : entries) {
            if (entry.parent() != null) {
                children.computeIfAbsent(entry.parent(), k -> new ArrayList<>()).add(entry.value());
            }
        }
        for (Map.Entry<String, List<String>> e : children.entrySet()) {
            VerbandCategoryValue parent = all.stream()
                    .filter(v -> v.getValue().equals(e.getKey()) && !v.isWithdrawn()
                            && pathIds.contains(v.getVerband().getId()))
                    .findFirst()
                    .orElse(null);
            if (parent == null || parent.getParent() != null) {
                // the parent is a subcategory in this preset: its children cannot go under it
                throw new BadRequestException("Categories can only be nested one level deep: " + e.getKey());
            }
            created.addAll(add(verband, path, group, all, parent.getId(), e.getValue(), revived));
        }
        Map<String, CategoryValueEntry> byText = entries.stream()
                .collect(Collectors.toMap(CategoryValueEntry::value, e -> e));
        for (VerbandCategoryValue value : created) {
            value.setBookable(byText.get(value.getValue()).bookable());
        }

        sync(group, revived);
        LOG.info("Member {} imported {} categories into category preset {} in association {}", member.id,
                created.size() + revived.size(), group.getId(), slug);
        VerbandCategoryGroupResponse view = view(group, verband, path);
        return new VerbandCategoryGroupImportResponse(view, false, Math.max(0, view.values().size() - before));
    }

    /** Creates a preset of the association with its values and syncs it; the association path must be locked. */
    private VerbandCategoryGroup createPreset(Verband verband, String name, boolean required, ExtensionRule rule,
            List<CategoryValueEntry> entries, boolean confirmReopen) {
        checkNameFree(verband, name, null);

        VerbandCategoryGroup group = new VerbandCategoryGroup(verband, name);
        group.setRequired(required);
        group.setExtensionRule(rule == null ? ExtensionRule.FREE : rule);
        groupRepository.persist(group);

        Map<String, VerbandCategoryValue> byText = new HashMap<>();
        int index = 0;
        for (CategoryValueEntry entry : CategoryValueTree.normalize(entries)) {
            VerbandCategoryValue value = new VerbandCategoryValue(group, verband, entry.value(), index++);
            value.setBookable(entry.bookable());
            value.setParent(entry.parent() == null ? null : byText.get(entry.parent()));
            valueRepository.persist(value);
            byText.put(entry.value(), value);
        }

        sync(group);
        requireConfirmedReopen(group, false, confirmReopen);
        return group;
    }

    /** The entries with their texts and parents trimmed, as a typed category would be. */
    private static List<CategoryValueEntry> trimmed(List<CategoryValueEntry> entries) {
        if (entries == null) {
            return List.of();
        }
        return entries.stream()
                .filter(Objects::nonNull)
                .map(e -> new CategoryValueEntry(e.value() == null ? null : e.value().trim(),
                        e.parent() == null || e.parent().isBlank() ? null : e.parent().trim(), e.bookable(),
                        e.hidden()))
                .toList();
    }

    /**
     * Changes a preset of the association, and syncs it. For a preset from an association above, only a stricter rule
     * than the one from above can be set, for the organizations below this association.
     *
     * @throws NotFoundException
     *             if the member does not manage the association, or the preset does not apply there
     * @throws PresetLockedException
     *             if the name or the mandatory flag of a preset from above would change
     * @throws BadRequestException
     *             if the rule for a preset from above would be looser than the one from above
     * @throws PresetConflictException
     *             if the new name is taken
     * @throws ReopenConfirmationRequiredException
     *             see {@link #create}
     */
    @Transactional
    public VerbandCategoryGroupResponse update(Member member, String slug, long id,
            VerbandCategoryGroupUpdateRequest request) {
        verbandRepository.lockHierarchyShared();
        Verband verband = verbandService.requireManaged(member, slug);
        List<Long> path = path(verband);
        VerbandCategoryGroup group = lockVisible(id, path);
        String name = request.name().trim();

        if (owns(verband, group)) {
            boolean wasRequired = group.isRequired();
            if (!name.equals(group.getName())) {
                checkNameFree(verband, name, group.getId());
                group.setName(name);
            }
            group.setRequired(request.required());
            group.setExtensionRule(request.extensionRule());
            sync(group);
            requireConfirmedReopen(group, wasRequired, request.confirmReopen());
        } else {
            if (!name.equals(group.getName()) || request.required() != group.isRequired()) {
                throw new PresetLockedException(
                        "Only the association a preset comes from can rename it or make it mandatory");
            }
            ExtensionRule above = ruleAbove(group, path);
            if (stricter(request.extensionRule(), above) != request.extensionRule()) {
                throw new BadRequestException("The rule can only get stricter than " + above + " below");
            }
            if (request.extensionRule() == above) {
                group.getRuleOverrides().remove(verband.getId());
            } else {
                group.getRuleOverrides().put(verband.getId(), request.extensionRule());
            }
            sync(group);
        }
        LOG.info("Member {} changed category preset {} in association {}", member.id, id, slug);
        return view(group, verband, path);
    }

    /**
     * Adds values to a preset, on the top level or under a top-level value, and syncs it. Values the preset has already
     * are left as they are. A withdrawn value comes back, and is shown again in the organizations; a value a
     * sub-association added becomes this association's. In a preset from above, what may be added follows the rule from
     * above.
     *
     * @throws NotFoundException
     *             if the member does not manage the association, or the preset does not apply there
     * @throws BadRequestException
     *             if the parent is no top-level value that applies here, or a value with subcategories would get a
     *             parent
     * @throws app.hopps.category.service.ExtensionNotAllowedException
     *             if the rule from above does not allow the values there
     * @throws PresetConflictException
     *             if another association, neither above nor below this one, has a value of the same text in the preset
     *             ({@link PresetConflictException#VALUE_TAKEN}), or a value that would get a parent has subcategories
     *             from associations below ({@link PresetConflictException#SUBCATEGORIES_BELOW})
     */
    @Transactional
    public VerbandCategoryGroupResponse addValues(Member member, String slug, long id,
            VerbandCategoryValuesRequest request) {
        verbandRepository.lockHierarchyShared();
        Verband verband = verbandService.requireManaged(member, slug);
        List<Long> path = path(verband);
        VerbandCategoryGroup group = lockVisible(id, path);
        List<VerbandCategoryValue> all = valueRepository.listOf(id);
        Set<Long> revived = new HashSet<>();
        add(verband, path, group, all, request.parentId(), request.values(), revived);
        sync(group, revived);
        return view(group, verband, path);
    }

    /**
     * Adds the texts to the preset under the parent (or on the top level), as described at {@link #addValues}, without
     * syncing.
     *
     * @param all
     *            all values of the preset; new ones are appended
     * @param revived
     *            collects the withdrawn values that came back
     *
     * @return the values that were created
     */
    private List<VerbandCategoryValue> add(Verband verband, List<Long> path, VerbandCategoryGroup group,
            List<VerbandCategoryValue> all, Long parentId, List<String> texts, Set<Long> revived) {
        Set<Long> pathIds = Set.copyOf(path);
        VerbandCategoryValue parent = parentId == null ? null : requireParent(all, parentId, pathIds, null);
        if (!owns(verband, group)) {
            CategoryGroupService.checkPlace(ruleAbove(group, path), parent == null);
        }

        Map<String, VerbandCategoryValue> byText = all.stream()
                .collect(Collectors.toMap(VerbandCategoryValue::getValue, v -> v));
        Set<Long> below = null;
        List<VerbandCategoryValue> created = new ArrayList<>();
        int index = valueRepository.maxSortIndex(group.getId()) + 1;
        for (String raw : texts == null ? List.<String> of() : texts) {
            String text = raw == null ? "" : raw.trim();
            if (text.isEmpty()) {
                continue;
            }
            VerbandCategoryValue existing = byText.get(text);
            if (existing == null) {
                VerbandCategoryValue value = new VerbandCategoryValue(group, verband, text, index++);
                value.setParent(parent);
                valueRepository.persist(value);
                all.add(value);
                byText.put(text, value);
                created.add(value);
                continue;
            }
            boolean applies = pathIds.contains(existing.getVerband().getId());
            if (!existing.isWithdrawn()) {
                if (applies) {
                    continue;
                }
                if (below == null) {
                    below = verbandRepository.subtree(verband.getId()).keySet();
                }
                if (!below.contains(existing.getVerband().getId())) {
                    throw new PresetConflictException(PresetConflictException.VALUE_TAKEN,
                            "An association in the hierarchy has the category " + text + " in this preset already");
                }
            }
            // a withdrawn value, or one a sub-association added: it becomes this association's
            if (existing == parent) {
                throw new BadRequestException("A category cannot be its own parent");
            }
            if (parent != null) {
                requireNoChildren(all, existing, pathIds);
            }
            if (existing.isWithdrawn()) {
                existing.setBookable(true);
                revived.add(existing.getId());
            }
            existing.setWithdrawn(false);
            existing.setVerband(verband);
            existing.setParent(parent);
        }
        return created;
    }

    /**
     * Moves a value of the association's own and sets whether it can be booked, and syncs the preset. Values from an
     * association above are locked.
     *
     * @throws NotFoundException
     *             if the member does not manage the association, or the preset or value does not apply there
     * @throws PresetLockedException
     *             if the value comes from an association above
     * @throws BadRequestException
     *             if the parent is no top-level value that applies here, or a value with subcategories would get a
     *             parent
     * @throws app.hopps.category.service.ExtensionNotAllowedException
     *             if the rule from above does not allow the new place
     * @throws PresetConflictException
     *             if the value would get a parent but associations below have added subcategories under it
     *             ({@link PresetConflictException#SUBCATEGORIES_BELOW})
     */
    @Transactional
    public VerbandCategoryGroupResponse updateValue(Member member, String slug, long id, long valueId,
            VerbandCategoryValueUpdateRequest request) {
        verbandRepository.lockHierarchyShared();
        Verband verband = verbandService.requireManaged(member, slug);
        List<Long> path = path(verband);
        Set<Long> pathIds = Set.copyOf(path);
        VerbandCategoryGroup group = lockVisible(id, path);
        List<VerbandCategoryValue> all = valueRepository.listOf(id);
        VerbandCategoryValue value = requireValue(all, valueId, pathIds);

        boolean moves = !Objects.equals(idOf(value.getParent()), request.parentId());
        if (!moves && request.bookable() == value.isBookable()) {
            return view(group, verband, path);
        }
        if (!value.getVerband().getId().equals(verband.getId())) {
            throw new PresetLockedException("A category from an association above can only be changed there");
        }
        if (moves) {
            VerbandCategoryValue parent = request.parentId() == null ? null
                    : requireParent(all, request.parentId(), pathIds, value);
            if (parent != null) {
                requireNoChildren(all, value, pathIds);
            }
            if (!owns(verband, group)) {
                CategoryGroupService.checkPlace(ruleAbove(group, path), parent == null);
            }
            value.setParent(parent);
        }
        value.setBookable(request.bookable());

        sync(group);
        return view(group, verband, path);
    }

    /**
     * Withdraws a value of the association's own, with its subcategories. In the organizations the values become own,
     * hidden values: bookings keep them. The value stays as a tombstone, so organizations joining later do not get it.
     *
     * @throws NotFoundException
     *             if the member does not manage the association, or the preset or value does not apply there
     * @throws PresetLockedException
     *             if the value comes from an association above
     */
    @Transactional
    public void withdrawValue(Member member, String slug, long id, long valueId) {
        verbandRepository.lockHierarchyShared();
        Verband verband = verbandService.requireManaged(member, slug);
        List<Long> path = path(verband);
        VerbandCategoryGroup group = lockVisible(id, path);
        List<VerbandCategoryValue> all = valueRepository.listOf(id);
        VerbandCategoryValue value = requireValue(all, valueId, Set.copyOf(path));
        if (!value.getVerband().getId().equals(verband.getId())) {
            throw new PresetLockedException("A category from an association above can only be withdrawn there");
        }
        value.setWithdrawn(true);
        for (VerbandCategoryValue child : all) {
            if (Objects.equals(idOf(child.getParent()), value.getId())) {
                child.setWithdrawn(true);
            }
        }
        sync(group);
        LOG.info("Member {} withdrew category {} of preset {} in association {}", member.id, valueId, id, slug);
    }

    /**
     * Withdraws a preset of the association's own. In the organizations the copies become own groups with own values,
     * so bookings keep them; organizations joining later do not get it.
     *
     * @throws NotFoundException
     *             if the member does not manage the association, or the preset does not apply there
     * @throws PresetLockedException
     *             if the preset comes from an association above
     */
    @Transactional
    public void withdraw(Member member, String slug, long id) {
        verbandRepository.lockHierarchyShared();
        Verband verband = verbandService.requireManaged(member, slug);
        VerbandCategoryGroup group = lockVisible(id, path(verband));
        if (!owns(verband, group)) {
            throw new PresetLockedException("A preset from an association above can only be withdrawn there");
        }
        entityManager
                .createQuery("update CategoryGroupValue v set v.preset = false, v.sourceValueId = null"
                        + " where v.categoryGroup.id in (select g.id from CategoryGroup g"
                        + " where g.sourceKey = :key and g.presetSource = :verband)")
                .setParameter("key", group.getSourceKey())
                .setParameter("verband", PresetSource.VERBAND)
                .executeUpdate();
        int released = entityManager
                .createQuery(
                        "update CategoryGroup g set g.preset = false, g.presetSource = null, g.extensionRule = :free"
                                + " where g.sourceKey = :key and g.presetSource = :verband")
                .setParameter("free", ExtensionRule.FREE)
                .setParameter("key", group.getSourceKey())
                .setParameter("verband", PresetSource.VERBAND)
                .executeUpdate();
        groupRepository.delete(group);
        LOG.info("Member {} withdrew category preset {} of association {}; {} organization(s) keep it as their own",
                member.id, id, slug, released);
    }

    // ── organizations joining, leaving, moving ──────────────────────────────────────────────────────────────────

    /**
     * Brings the organization's copies in line with the associations above it, after it joined, left or moved: copies
     * of presets that no longer apply become own groups with own values, presets that apply now are taken over, and the
     * others are synced. Bookings stay as they are; confirmed transactions are not reset to draft by a mandatory preset
     * taken over here. The caller holds the locks (see the class), e.g. {@link #lockFor} of the association joined or
     * left.
     */
    public void reconcile(Organization organization) {
        Verband verband = organization.getVerband();
        List<Long> path = verband == null ? List.of() : path(verband);
        List<VerbandCategoryGroup> groups = groupRepository.listOf(path);
        Set<String> keys = groups.stream().map(VerbandCategoryGroup::getSourceKey).collect(Collectors.toSet());
        for (CategoryGroup copy : categoryGroupRepository.list("organization.id = ?1 and presetSource = ?2",
                organization.getId(), PresetSource.VERBAND)) {
            if (!keys.contains(copy.getSourceKey())) {
                release(copy);
            }
        }
        for (VerbandCategoryGroup group : groups) {
            syncCopy(organization, group, valueRepository.listOf(group.getId()),
                    segment(path, group.getVerband().getId()), Set.of());
        }
    }

    /**
     * Locks what an organization joining or leaving the association needs, before anything about the organization is
     * read or written (see the class): the hierarchy, shared, then the association and all above it.
     */
    public void lockFor(Verband verband) {
        verbandRepository.lockHierarchyShared();
        verbandRepository.lockAll(path(verband));
    }

    /**
     * The associations whose rows a move of the association below {@code newParent} has to lock, in one go
     * ({@link VerbandRepository#lockAll}) before it moves: its old place (itself and all above it), its new place and
     * everything below it.
     */
    public Set<Long> locksForMove(Verband verband, Verband newParent) {
        Set<Long> ids = new HashSet<>(path(verband));
        if (newParent != null) {
            ids.addAll(path(newParent));
        }
        ids.addAll(verbandRepository.subtree(verband.getId()).keySet());
        return ids;
    }

    /**
     * Refuses a move of the association below {@code newParent} that would bring two presets of the same name, one of
     * the new place and one of the association or those below it, into the same organizations: names stay unique along
     * every path, as {@link #checkNameFree} keeps them. Runs before anything changes; the caller holds the locks of
     * {@link #locksForMove}.
     *
     * @throws PresetConflictException
     *             with {@link PresetConflictException#NAME_TAKEN} if a preset name clashes
     */
    public void checkMove(Verband verband, Verband newParent) {
        if (newParent == null) {
            return;
        }
        List<VerbandCategoryGroup> above = groupRepository.listOf(path(newParent));
        if (above.isEmpty()) {
            return;
        }
        for (VerbandCategoryGroup moving : groupRepository
                .listOf(verbandRepository.subtree(verband.getId()).keySet())) {
            for (VerbandCategoryGroup other : above) {
                if (!other.getId().equals(moving.getId()) && other.getName().equalsIgnoreCase(moving.getName())) {
                    throw new PresetConflictException(PresetConflictException.NAME_TAKEN,
                            "A preset named " + moving.getName() + " applies at the new place already");
                }
            }
        }
    }

    /**
     * After the association moved: what it and the associations below it added to presets of associations that are no
     * longer above it is withdrawn there (values become tombstones, stricter rules go), and so is what they added under
     * a value of an association no longer above it, in any preset: that parent no longer applies below, and the value
     * would otherwise turn up on the top level. Every organization below takes over the presets of its new place and
     * keeps those of its old place as own groups. The caller holds the locks of {@link #locksForMove}.
     *
     * @param oldPath
     *            the association and those above it before the move ({@link #path})
     */
    public void moved(Verband verband, List<Long> oldPath) {
        Set<Long> lost = new HashSet<>(oldPath);
        lost.removeAll(path(verband));
        Set<Long> below = verbandRepository.subtree(verband.getId()).keySet();
        if (!lost.isEmpty() && !below.isEmpty()) {
            int withdrawn = entityManager
                    .createQuery("update VerbandCategoryValue v set v.withdrawn = true"
                            + " where v.withdrawn = false and v.verband.id in :below"
                            + " and v.group.id in (select g.id from VerbandCategoryGroup g where g.verband.id in :lost)")
                    .setParameter("below", below)
                    .setParameter("lost", lost)
                    .executeUpdate();
            withdrawn += entityManager
                    .createQuery("update VerbandCategoryValue v set v.withdrawn = true"
                            + " where v.withdrawn = false and v.verband.id in :below"
                            + " and v.parent.id in (select p.id from VerbandCategoryValue p where p.verband.id in :lost)")
                    .setParameter("below", below)
                    .setParameter("lost", lost)
                    .executeUpdate();
            entityManager
                    .createNativeQuery("delete from verband_category_group_rule where verband_id in (:below)"
                            + " and group_id in (select id from verband_category_group where verband_id in (:lost))")
                    .setParameter("below", below)
                    .setParameter("lost", lost)
                    .executeUpdate();
            LOG.info("Association {} moved; {} category value(s) it or those below it added above were withdrawn",
                    verband.getId(), withdrawn);
        }
        if (!below.isEmpty()) {
            organizationRepository.list("verband.id in ?1 and deletedAt is null", below)
                    .forEach(this::reconcile);
        }
    }

    // ── sync ────────────────────────────────────────────────────────────────────────────────────────────────────

    /** Syncs the preset into the copy of every organization below its association, creating missing copies. */
    void sync(VerbandCategoryGroup group) {
        sync(group, Set.of());
    }

    /**
     * {@link #sync(VerbandCategoryGroup)}, showing the copies of the given values again in every organization: they
     * were withdrawn, and so hidden there, and have just come back.
     */
    private void sync(VerbandCategoryGroup group, Set<Long> shownAgain) {
        long ownerId = group.getVerband().getId();
        Map<Long, Long> parents = verbandRepository.subtree(ownerId);
        if (parents.isEmpty()) {
            return;
        }
        List<VerbandCategoryValue> values = valueRepository.listOf(group.getId());
        List<Organization> organizations = organizationRepository.list("verband.id in ?1 and deletedAt is null",
                parents.keySet());
        for (Organization organization : organizations) {
            List<Long> path = new ArrayList<>();
            Set<Long> seen = new HashSet<>();
            for (Long id = organization.getVerband().getId(); id != null && seen.add(id); id = parents.get(id)) {
                path.add(id);
                if (id == ownerId) {
                    break;
                }
            }
            syncCopy(organization, group, values, path, shownAgain);
        }
    }

    /**
     * Makes the organization's copy of the preset match it, creating the copy if there is none.
     *
     * @param values
     *            all values of the preset, withdrawn ones included
     * @param path
     *            the associations from the organization's up to the preset's: only their values apply, only their rules
     *            count
     * @param shownAgain
     *            template values whose copies are shown again
     */
    private void syncCopy(Organization organization, VerbandCategoryGroup group, List<VerbandCategoryValue> values,
            List<Long> path, Set<Long> shownAgain) {
        CategoryGroup copy = categoryGroupRepository
                .find("organization.id = ?1 and sourceKey = ?2 and presetSource = ?3", organization.getId(),
                        group.getSourceKey(), PresetSource.VERBAND)
                .firstResult();
        List<CategoryGroupValue> own = new ArrayList<>();
        if (copy == null) {
            copy = adopt(organization, group);
        } else {
            own.addAll(categoryGroupValueRepository.list("categoryGroup.id", copy.getId()));
        }
        copy.setName(group.getName());
        copy.setRequired(group.isRequired());
        copy.setPreset(true);
        copy.setPresetSource(PresetSource.VERBAND);
        copy.setExtensionRule(ruleOf(group, path));

        Set<Long> pathIds = Set.copyOf(path);
        List<VerbandCategoryValue> applying = values.stream()
                .filter(v -> !v.isWithdrawn() && pathIds.contains(v.getVerband().getId()))
                .sorted(Comparator.comparing((VerbandCategoryValue v) -> v.getParent() != null)
                        .thenComparing(VerbandCategoryValue::getSortIndex)
                        .thenComparing(VerbandCategoryValue::getId))
                .toList();
        Set<Long> withdrawn = values.stream()
                .filter(VerbandCategoryValue::isWithdrawn)
                .map(VerbandCategoryValue::getId)
                .collect(Collectors.toSet());

        Map<Long, CategoryGroupValue> bySource = new HashMap<>();
        Map<String, CategoryGroupValue> byText = new HashMap<>();
        int next = 0;
        for (CategoryGroupValue value : own) {
            if (value.getSourceValueId() != null) {
                bySource.put(value.getSourceValueId(), value);
            }
            byText.put(value.getValue(), value);
            next = Math.max(next, value.getSortIndex() + 1);
        }

        Map<Long, CategoryGroupValue> copies = new HashMap<>();
        for (VerbandCategoryValue template : applying) {
            if (template.getParent() != null && !copies.containsKey(template.getParent().getId())) {
                // its parent does not apply here: it does not either, rather than turning up on the top level
                continue;
            }
            CategoryGroupValue value = bySource.get(template.getId());
            if (value == null) {
                // an own value of the same text becomes the preset one: bookings carry the text, so nothing is lost
                value = byText.get(template.getValue());
            }
            if (value == null) {
                value = new CategoryGroupValue(copy, template.getValue(), next++);
                categoryGroupValueRepository.persist(value);
                own.add(value);
                byText.put(value.getValue(), value);
            }
            value.setPreset(true);
            value.setSourceValueId(template.getId());
            value.setBookable(template.isBookable());
            if (shownAgain.contains(template.getId())) {
                value.setHidden(false);
            }
            CategoryGroupValue parent = template.getParent() == null ? null
                    : copies.get(template.getParent().getId());
            if (!Objects.equals(idOf(value.getParent()), idOf(parent))) {
                if (parent != null) {
                    // two levels at most: own subcategories go along under the new parent
                    for (CategoryGroupValue child : own) {
                        if (child != value && Objects.equals(idOf(child.getParent()), value.getId())) {
                            child.setParent(parent);
                        }
                    }
                }
                value.setParent(parent);
            }
            copies.put(template.getId(), value);
        }

        for (CategoryGroupValue value : own) {
            Long source = value.getSourceValueId();
            if (source != null && !copies.containsKey(source)) {
                value.setSourceValueId(null);
                value.setPreset(false);
                if (withdrawn.contains(source)) {
                    value.setHidden(true);
                }
            }
        }
    }

    /**
     * Creates the organization's copy of the preset, for its whole organization (the root bommel). An own group of the
     * same name, regardless of case, gets {@value #OLD_SUFFIX}; one that happens to carry the preset's source key
     * (imported from an export of a copy) gets a key of its own.
     */
    private CategoryGroup adopt(Organization organization, VerbandCategoryGroup group) {
        for (CategoryGroup same : categoryGroupRepository.list("organization.id = ?1 and lower(name) = lower(?2)",
                organization.getId(), group.getName())) {
            if (same.getPresetSource() != PresetSource.VERBAND) {
                same.setName(same.getName() + OLD_SUFFIX);
            }
        }
        for (CategoryGroup keyed : categoryGroupRepository.list("organization.id = ?1 and sourceKey = ?2",
                organization.getId(), group.getSourceKey())) {
            keyed.setSourceKey(UUID.randomUUID().toString());
        }
        CategoryGroup copy = new CategoryGroup();
        copy.setName(group.getName());
        copy.setOrganization(organization);
        copy.setBommels(new HashSet<>(Set.of(organization.getRootBommel())));
        copy.setSourceKey(group.getSourceKey());
        copy.setPreset(true);
        copy.setPresetSource(PresetSource.VERBAND);
        copy.setExtensionRule(group.getExtensionRule());
        categoryGroupRepository.persist(copy);
        return copy;
    }

    /** Turns a copy into an own group with own values; nothing is hidden. */
    private void release(CategoryGroup copy) {
        copy.setPreset(false);
        copy.setPresetSource(null);
        copy.setExtensionRule(ExtensionRule.FREE);
        for (CategoryGroupValue value : categoryGroupValueRepository.list("categoryGroup.id", copy.getId())) {
            value.setPreset(false);
            value.setSourceValueId(null);
        }
    }

    // ── mandatory ───────────────────────────────────────────────────────────────────────────────────────────────

    /**
     * When the preset just became mandatory: resets the confirmed transactions without a value for it to draft, if the
     * request confirmed that; refuses the change otherwise.
     */
    private void requireConfirmedReopen(VerbandCategoryGroup group, boolean wasRequired, boolean confirmed) {
        if (!group.isRequired() || wasRequired) {
            return;
        }
        Map<Long, List<Long>> affected = affected(group.getSourceKey(), null);
        long count = count(affected);
        if (count == 0) {
            return;
        }
        if (!confirmed) {
            throw new ReopenConfirmationRequiredException(count, affected.size());
        }
        categoryGroupService.reopenTransactions(
                affected.values().stream().flatMap(List::stream).toList());
    }

    /**
     * The confirmed transactions on a bommel that have no value for the organization's copy of the preset, by
     * organization; organizations without any are left out.
     *
     * @param verbandIds
     *            only the organizations of these associations, or null for all
     */
    private Map<Long, List<Long>> affected(String sourceKey, Collection<Long> verbandIds) {
        String query = "select g.organization.id, t.id from Transaction t, CategoryGroup g"
                + " where g.sourceKey = :key and g.presetSource = :verband and t.organization = g.organization"
                + " and t.status = :confirmed and t.bommel is not null"
                + " and not exists (select 1 from TransactionCategoryValue tcv where tcv.transaction = t"
                + " and tcv.categoryGroupId = g.id and tcv.value is not null and tcv.value <> '')"
                + (verbandIds == null ? "" : " and g.organization.verband.id in :verbandIds");
        var typed = entityManager.createQuery(query, Object[].class)
                .setParameter("key", sourceKey)
                .setParameter("verband", PresetSource.VERBAND)
                .setParameter("confirmed", TransactionStatus.CONFIRMED);
        if (verbandIds != null) {
            if (verbandIds.isEmpty()) {
                return Map.of();
            }
            typed.setParameter("verbandIds", verbandIds);
        }
        Map<Long, List<Long>> byOrganization = new LinkedHashMap<>();
        for (Object[] row : typed.getResultList()) {
            byOrganization.computeIfAbsent((Long) row[0], k -> new ArrayList<>()).add((Long) row[1]);
        }
        return byOrganization;
    }

    private static long count(Map<Long, List<Long>> affected) {
        return affected.values().stream().mapToLong(List::size).sum();
    }

    // ── helpers ─────────────────────────────────────────────────────────────────────────────────────────────────

    /** The response for the preset as seen from the association. */
    private VerbandCategoryGroupResponse view(VerbandCategoryGroup group, Verband verband, List<Long> path) {
        boolean inherited = !owns(verband, group);
        List<Long> segment = segment(path, group.getVerband().getId());
        Set<Long> pathIds = Set.copyOf(path);
        List<VerbandCategoryValue> applying = valueRepository.listOf(group.getId())
                .stream()
                .filter(v -> !v.isWithdrawn() && pathIds.contains(v.getVerband().getId()))
                .toList();
        List<VerbandCategoryValueResponse> values = new ArrayList<>();
        for (VerbandCategoryValue top : applying) {
            if (top.getParent() != null) {
                continue;
            }
            values.add(response(top, verband));
            for (VerbandCategoryValue child : applying) {
                if (child.getParent() != null && child.getParent().getId().equals(top.getId())) {
                    values.add(response(child, verband));
                }
            }
        }
        return new VerbandCategoryGroupResponse(group.getId(), group.getName(), group.isRequired(),
                ruleOf(group, segment), inherited ? ruleAbove(group, path) : null, inherited,
                VerbandRef.of(group.getVerband()), group.getSourceKey(), values);
    }

    private static VerbandCategoryValueResponse response(VerbandCategoryValue value, Verband verband) {
        VerbandCategoryValue parent = value.getParent();
        return new VerbandCategoryValueResponse(value.getId(), value.getValue(), parent == null ? null : parent.getId(),
                parent == null ? null : parent.getValue(), value.isBookable(), value.getSortIndex(),
                !value.getVerband().getId().equals(verband.getId()));
    }

    /** The preset, if it applies to the association (belongs to it or to one above it); 404 otherwise. */
    private VerbandCategoryGroup requireVisible(long id, List<Long> path) {
        VerbandCategoryGroup group = groupRepository.findById(id);
        if (group == null || !path.contains(group.getVerband().getId())) {
            throw new NotFoundException("No category preset " + id);
        }
        return group;
    }

    /**
     * {@link #requireVisible}, then locks the association and all above it (among them the one the preset belongs to)
     * and reads the preset again under the lock. Locking the whole path, not just the preset's association, keeps an
     * association and one below it from both passing {@link #checkNameFree} at the same moment.
     */
    private VerbandCategoryGroup lockVisible(long id, List<Long> path) {
        VerbandCategoryGroup group = requireVisible(id, path);
        verbandRepository.lockAll(path);
        try {
            entityManager.refresh(group);
        } catch (EntityNotFoundException e) {
            throw new NotFoundException("No category preset " + id);
        }
        return group;
    }

    /** A value of the preset that applies to the association and is not withdrawn; 404 otherwise. */
    private static VerbandCategoryValue requireValue(List<VerbandCategoryValue> all, long valueId, Set<Long> pathIds) {
        return all.stream()
                .filter(v -> v.getId().equals(valueId) && !v.isWithdrawn()
                        && pathIds.contains(v.getVerband().getId()))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("No category " + valueId));
    }

    /**
     * A top-level value that applies to the association and is not withdrawn, other than {@code self}; 400 otherwise.
     */
    private static VerbandCategoryValue requireParent(List<VerbandCategoryValue> all, long parentId, Set<Long> pathIds,
            VerbandCategoryValue self) {
        VerbandCategoryValue parent = all.stream()
                .filter(v -> v.getId().equals(parentId) && !v.isWithdrawn()
                        && pathIds.contains(v.getVerband().getId()))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Parent is not part of this preset: " + parentId));
        if (parent == self) {
            throw new BadRequestException("A category cannot be its own parent");
        }
        if (parent.getParent() != null) {
            throw new BadRequestException("Categories can only be nested one level deep");
        }
        return parent;
    }

    /**
     * Two levels at most: a value that gets a parent must have no subcategories. 400 for subcategories the association
     * sees; 409 {@link PresetConflictException#SUBCATEGORIES_BELOW} for those only associations below it have added, as
     * the association cannot see them, let alone withdraw them.
     */
    private static void requireNoChildren(List<VerbandCategoryValue> all, VerbandCategoryValue value,
            Set<Long> pathIds) {
        boolean fromBelow = false;
        for (VerbandCategoryValue child : all) {
            if (child.isWithdrawn() || !Objects.equals(idOf(child.getParent()), value.getId())) {
                continue;
            }
            if (pathIds.contains(child.getVerband().getId())) {
                throw new BadRequestException("A category with subcategories cannot be put under another one");
            }
            fromBelow = true;
        }
        if (fromBelow) {
            throw new PresetConflictException(PresetConflictException.SUBCATEGORIES_BELOW,
                    "Associations below have added subcategories under " + value.getValue()
                            + "; it cannot be put under another category while they exist");
        }
    }

    /** Whether no preset of the same name applies above or below the association. */
    private void checkNameFree(Verband verband, String name, Long except) {
        Set<Long> ids = new HashSet<>(path(verband));
        ids.addAll(verbandRepository.subtree(verband.getId()).keySet());
        for (VerbandCategoryGroup other : groupRepository.listOf(ids)) {
            if (!other.getId().equals(except) && other.getName().equalsIgnoreCase(name)) {
                throw new PresetConflictException(PresetConflictException.NAME_TAKEN,
                        "A preset named " + name + " applies here already");
            }
        }
    }

    private static boolean owns(Verband verband, VerbandCategoryGroup group) {
        return group.getVerband().getId().equals(verband.getId());
    }

    /**
     * The associations from this one up to the top, as far as they are not deleted (as
     * {@link VerbandRepository#chainUp}).
     */
    static List<Long> path(Verband verband) {
        List<Long> path = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (Verband current = verband; current != null && current.getDeletedAt() == null
                && seen.add(current.getId()); current = current.getParent()) {
            path.add(current.getId());
        }
        return path;
    }

    /** The part of the path up to and including the preset's association. */
    private static List<Long> segment(List<Long> path, long ownerId) {
        int index = path.indexOf(ownerId);
        return index < 0 ? path : path.subList(0, index + 1);
    }

    /** The rule that applies below the first association of the path: the strictest from the preset's down to it. */
    private static ExtensionRule ruleOf(VerbandCategoryGroup group, List<Long> path) {
        ExtensionRule rule = group.getExtensionRule();
        for (Long id : segment(path, group.getVerband().getId())) {
            ExtensionRule override = group.getRuleOverrides().get(id);
            if (override != null && !id.equals(group.getVerband().getId())) {
                rule = stricter(rule, override);
            }
        }
        return rule;
    }

    /** The rule that applies to what the first association of the path adds: the one from above it. */
    private static ExtensionRule ruleAbove(VerbandCategoryGroup group, List<Long> path) {
        return ruleOf(group, path.subList(1, path.size()));
    }

    private static ExtensionRule stricter(ExtensionRule one, ExtensionRule other) {
        return one.ordinal() <= other.ordinal() ? one : other;
    }

    private static Long idOf(Object value) {
        if (value instanceof CategoryGroupValue v) {
            return v.getId();
        }
        if (value instanceof VerbandCategoryValue v) {
            return v.getId();
        }
        return null;
    }
}
