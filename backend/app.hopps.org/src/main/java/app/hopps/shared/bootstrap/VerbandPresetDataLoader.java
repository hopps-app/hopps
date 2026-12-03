package app.hopps.shared.bootstrap;

import app.hopps.category.api.dto.CategoryValueEntry;
import app.hopps.category.domain.ExtensionRule;
import app.hopps.member.domain.Member;
import app.hopps.verband.api.dto.VerbandCategoryGroupCreateRequest;
import app.hopps.verband.domain.Verband;
import app.hopps.verband.domain.VerbandManager;
import app.hopps.verband.repository.VerbandManagerRepository;
import app.hopps.verband.repository.VerbandRepository;
import app.hopps.verband.service.VerbandPresetService;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

import java.util.Comparator;
import java.util.List;

/**
 * Loads the category presets of associations (order=110). Each preset is created through
 * {@link VerbandPresetService#create} on behalf of one of the association's managers, so the organizations below get
 * their copies exactly as they would from the association's page. Runs after {@link SequenceLoader}: creating a preset
 * persists entities whose ids come from the sequences, which must not collide with the ids of the loaded data.
 */
@ApplicationScoped
public class VerbandPresetDataLoader implements EntityDataLoader<TestdataConfig.VerbandCategoryGroupData> {

    private static final int ORDER = 110;

    @Inject
    VerbandRepository verbandRepository;

    @Inject
    VerbandManagerRepository verbandManagerRepository;

    @Inject
    VerbandPresetService verbandPresetService;

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public String getName() {
        return "VerbandPreset";
    }

    @Override
    public void loadData(TestdataConfig config, EntityManager entityManager) {
        List<TestdataConfig.VerbandCategoryGroupData> presets = config.getVerbandCategoryGroups();
        if (presets == null || presets.isEmpty()) {
            Log.info("No association category presets to load");
            return;
        }

        Log.infof("Loading %d association category presets", presets.size());

        for (TestdataConfig.VerbandCategoryGroupData preset : presets) {
            Verband verband = verbandRepository.findById(preset.getVerbandId());
            if (verband == null) {
                throw new IllegalStateException("No association " + preset.getVerbandId() + " for preset "
                        + preset.getName());
            }
            Member manager = verbandManagerRepository.listWithMembers(List.of(verband.getId()))
                    .stream()
                    .min(Comparator.comparingLong(appointment -> appointment.id))
                    .map(VerbandManager::getMember)
                    .orElseThrow(() -> new IllegalStateException(
                            "Association " + verband.getSlug() + " needs a manager to create preset "
                                    + preset.getName()));

            List<CategoryValueEntry> values = (preset.getValues() != null ? preset.getValues() : List.<String> of())
                    .stream()
                    .map(CategoryValueEntry::of)
                    .toList();
            ExtensionRule rule = preset.getExtensionRule() == null ? null
                    : ExtensionRule.valueOf(preset.getExtensionRule());
            verbandPresetService.create(manager, verband.getSlug(),
                    new VerbandCategoryGroupCreateRequest(preset.getName(), preset.isRequired(), rule, values, true));

            Log.debugf("Loaded association category preset: %s (association %s, %d values)", preset.getName(),
                    verband.getSlug(), values.size());
        }
    }
}
