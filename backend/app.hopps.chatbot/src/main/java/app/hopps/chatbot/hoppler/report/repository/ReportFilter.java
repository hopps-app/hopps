package app.hopps.chatbot.hoppler.report.repository;

import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.report.domain.ReportStatus;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the team narrows the reports down to. Every value is optional; the values combine with AND.
 *
 * @param org
 *            part of the Verein name, case-insensitive
 * @param q
 *            part of the title or the description, case-insensitive
 * @param from
 *            reports created at or after this instant
 * @param to
 *            reports created before this instant
 */
public record ReportFilter(ReportType type, Topic topic, ReportStatus status, ReportSource source, String org,
        String q, Instant from, Instant to) {

    /** The WHERE part of a query on {@code Report}, empty when nothing is set. */
    public String where() {
        List<String> parts = new ArrayList<>();
        if (type != null) {
            parts.add("r.type = :type");
        }
        if (topic != null) {
            parts.add("r.topic = :topic");
        }
        if (status != null) {
            parts.add("r.status = :status");
        }
        if (source != null) {
            parts.add("r.source = :source");
        }
        if (hasText(org)) {
            parts.add("r.reporterOrgName ilike :org escape '\\'");
        }
        if (hasText(q)) {
            parts.add("(r.title ilike :q escape '\\' or r.description ilike :q escape '\\')");
        }
        if (from != null) {
            parts.add("r.createdAt >= :from");
        }
        if (to != null) {
            parts.add("r.createdAt < :to");
        }
        return parts.isEmpty() ? "" : " where " + String.join(" and ", parts);
    }

    /** The values for the names used in {@link #where()}. */
    public Map<String, Object> parameters() {
        Map<String, Object> values = new HashMap<>();
        if (type != null) {
            values.put("type", type);
        }
        if (topic != null) {
            values.put("topic", topic);
        }
        if (status != null) {
            values.put("status", status);
        }
        if (source != null) {
            values.put("source", source);
        }
        if (hasText(org)) {
            values.put("org", contains(org));
        }
        if (hasText(q)) {
            values.put("q", contains(q));
        }
        if (from != null) {
            values.put("from", from);
        }
        if (to != null) {
            values.put("to", to);
        }
        return values;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    /** A LIKE pattern for "contains": the wildcards the person typed are taken literally. */
    private static String contains(String value) {
        String escaped = value.strip().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
