package app.hopps.verband.domain;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * A value of a {@link VerbandCategoryGroup}, added by the template's association or by a sub-association below it
 * ({@link #getVerband()}); only the organizations below the association that added it get it. Two levels at most, like
 * the values of an organization. The text is unique per template, across all associations.
 * <p>
 * Never deleted on its own: a withdrawn value stays as a tombstone ({@link #isWithdrawn()}), so organizations created
 * later do not get it, while the organizations that had it keep it as an own, hidden value.
 */
@Entity
@Table(name = "verband_category_value")
public class VerbandCategoryValue extends PanacheEntity {

    @NotNull
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "group_id")
    private VerbandCategoryGroup group;

    /** The association that added the value: the template's own or a sub-association below it. */
    @NotNull
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "verband_id")
    private Verband verband;

    @NotBlank
    @Column(columnDefinition = "text", nullable = false)
    private String value;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private VerbandCategoryValue parent;

    private boolean bookable = true;

    @Column(name = "sort_index")
    private int sortIndex;

    private boolean withdrawn;

    public VerbandCategoryValue() {
        // for JPA
    }

    public VerbandCategoryValue(VerbandCategoryGroup group, Verband verband, String value, int sortIndex) {
        this.group = group;
        this.verband = verband;
        this.value = value;
        this.sortIndex = sortIndex;
    }

    public Long getId() {
        return id;
    }

    public VerbandCategoryGroup getGroup() {
        return group;
    }

    public Verband getVerband() {
        return verband;
    }

    public void setVerband(Verband verband) {
        this.verband = verband;
    }

    public String getValue() {
        return value;
    }

    public VerbandCategoryValue getParent() {
        return parent;
    }

    public void setParent(VerbandCategoryValue parent) {
        this.parent = parent;
    }

    public boolean isBookable() {
        return bookable;
    }

    public void setBookable(boolean bookable) {
        this.bookable = bookable;
    }

    public int getSortIndex() {
        return sortIndex;
    }

    public void setSortIndex(int sortIndex) {
        this.sortIndex = sortIndex;
    }

    public boolean isWithdrawn() {
        return withdrawn;
    }

    public void setWithdrawn(boolean withdrawn) {
        this.withdrawn = withdrawn;
    }
}
