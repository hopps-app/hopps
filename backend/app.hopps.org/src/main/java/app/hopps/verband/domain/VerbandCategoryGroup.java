package app.hopps.verband.domain;

import app.hopps.category.domain.ExtensionRule;
import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A category group an association presets for every organization below it, kept as a template that belongs to the
 * association. Each organization below holds a copy ({@code CategoryGroup} with preset source {@code VERBAND} and this
 * template's {@link #getSourceKey() source key}); every change here is synced into the copies.
 * <p>
 * Sub-associations may add values within the {@link #getExtensionRule() rule} and set a stricter rule for the
 * organizations below them ({@link #getRuleOverrides()}).
 */
@Entity
@Table(name = "verband_category_group")
public class VerbandCategoryGroup extends PanacheEntity {

    @NotNull
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "verband_id")
    private Verband verband;

    @NotBlank
    @Size(max = 255)
    private String name;

    private boolean required;

    /** What may be added below the association; sub-associations may only make it stricter. */
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "extension_rule")
    private ExtensionRule extensionRule = ExtensionRule.FREE;

    /** Links the copies in the organizations to this template; never changes. */
    @NotBlank
    @Column(name = "source_key", nullable = false, updatable = false)
    private String sourceKey = UUID.randomUUID().toString();

    /** The stricter rule a sub-association set for the organizations below it, by the sub-association's id. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "verband_category_group_rule", joinColumns = @JoinColumn(name = "group_id"))
    @MapKeyColumn(name = "verband_id")
    @Column(name = "extension_rule")
    @Enumerated(EnumType.STRING)
    private Map<Long, ExtensionRule> ruleOverrides = new HashMap<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public VerbandCategoryGroup() {
        // for JPA
    }

    public VerbandCategoryGroup(Verband verband, String name) {
        this.verband = verband;
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public Verband getVerband() {
        return verband;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isRequired() {
        return required;
    }

    public void setRequired(boolean required) {
        this.required = required;
    }

    public ExtensionRule getExtensionRule() {
        return extensionRule;
    }

    public void setExtensionRule(ExtensionRule extensionRule) {
        this.extensionRule = extensionRule;
    }

    public String getSourceKey() {
        return sourceKey;
    }

    public Map<Long, ExtensionRule> getRuleOverrides() {
        return ruleOverrides;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
