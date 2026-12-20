package app.hopps.chatbot.hoppler.conversation.domain;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * One chat of a person with Hoppler. Logged-in callers are identified by {@code userSub}, anonymous website visitors
 * only by a signed conversation token.
 */
@Entity
@Table(name = "conversation")
public class Conversation {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ConversationChannel channel;

    /** Subject of the token, {@code null} when anonymous. */
    @Column(name = "user_sub")
    private String userSub;

    @Column(name = "org_id")
    private Long orgId;

    @Column(name = "org_name")
    private String orgName;

    @Column(nullable = false)
    private String lang;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_activity_at", nullable = false)
    private Instant lastActivityAt;

    protected Conversation() {
    }

    public Conversation(ConversationChannel channel, String lang, Instant now) {
        this.id = UUID.randomUUID();
        this.channel = channel;
        this.lang = lang;
        this.createdAt = now;
        this.lastActivityAt = now;
    }

    public UUID getId() {
        return id;
    }

    public ConversationChannel getChannel() {
        return channel;
    }

    public String getUserSub() {
        return userSub;
    }

    public Long getOrgId() {
        return orgId;
    }

    public String getOrgName() {
        return orgName;
    }

    public String getLang() {
        return lang;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastActivityAt() {
        return lastActivityAt;
    }

    public void setUser(String userSub, Long orgId, String orgName) {
        this.userSub = userSub;
        this.orgId = orgId;
        this.orgName = orgName;
    }
}
