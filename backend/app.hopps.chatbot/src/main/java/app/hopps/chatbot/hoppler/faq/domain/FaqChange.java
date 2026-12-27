package app.hopps.chatbot.hoppler.faq.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/** One step in the history of a FAQ entry: who did what and when, with the entry before and after as JSON. */
@Entity
@Table(name = "faq_entry_change")
public class FaqChange {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "entry_id", nullable = false)
    private String entryId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FaqAction action;

    @Column(name = "changed_by", nullable = false)
    private String changedBy;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "before_state")
    private String beforeState;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "after_state")
    private String afterState;

    protected FaqChange() {
    }

    public FaqChange(String entryId, FaqAction action, String changedBy, Instant changedAt, String beforeState,
            String afterState) {
        this.entryId = entryId;
        this.action = action;
        this.changedBy = changedBy;
        this.changedAt = changedAt;
        this.beforeState = beforeState;
        this.afterState = afterState;
    }

    public Long getId() {
        return id;
    }

    public String getEntryId() {
        return entryId;
    }

    public FaqAction getAction() {
        return action;
    }

    public String getChangedBy() {
        return changedBy;
    }

    public Instant getChangedAt() {
        return changedAt;
    }

    public String getBeforeState() {
        return beforeState;
    }

    public String getAfterState() {
        return afterState;
    }
}
