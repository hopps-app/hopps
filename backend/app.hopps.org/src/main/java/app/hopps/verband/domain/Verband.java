package app.hopps.verband.domain;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/**
 * An association (Verband): it groups organizations ({@code Organization#getVerband()}) and further associations below
 * it ({@link #getParent()}). Its managers ({@link VerbandManager}) act as owners in every organization below it and
 * below all of its sub-associations.
 * <p>
 * Never serialized as is: the API answers with records of its own. Soft-deleted like an organization
 * ({@link #getDeletedAt()}), but not hidden by a restriction, so an organization's lazy reference to a deleted
 * association still loads; whoever decides on access filters deleted ones out.
 */
@Entity
public class Verband extends PanacheEntity {

    @NotBlank
    @Column(nullable = false)
    private String name;

    @NotBlank
    @Pattern(regexp = "^[a-z0-9][a-z0-9-]*[a-z0-9]$")
    @Column(nullable = false, unique = true)
    private String slug;

    /** The association above this one, or null for a top-level association. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private Verband parent;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Soft-delete marker; null while the association is active. */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    public Verband() {
        // for JPA
    }

    public Verband(String name, String slug, Verband parent) {
        this.name = name;
        this.slug = slug;
        this.parent = parent;
    }

    /** The id; reading it leaves a lazy proxy uninitialized. */
    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public Verband getParent() {
        return parent;
    }

    public void setParent(Verband parent) {
        this.parent = parent;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(Instant deletedAt) {
        this.deletedAt = deletedAt;
    }
}
