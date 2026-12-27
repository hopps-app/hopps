package app.hopps.chatbot.hoppler.report.kind;

import app.hopps.chatbot.hoppler.shared.domain.MessageMode;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** All report kinds, found by type or by the mode of a message. */
@ApplicationScoped
public class ReportKinds {

    private final Map<ReportType, ReportKind> byType = new EnumMap<>(ReportType.class);

    @Inject
    public ReportKinds(Instance<ReportKind> kinds) {
        this(kinds.stream().toList());
    }

    public ReportKinds(List<ReportKind> kinds) {
        for (ReportKind kind : kinds) {
            if (byType.put(kind.type(), kind) != null) {
                throw new IllegalStateException("Two report kinds for " + kind.type());
            }
        }
    }

    public Optional<ReportKind> get(ReportType type) {
        return Optional.ofNullable(byType.get(type));
    }

    /** The kind a message in this mode starts; empty for a plain question. */
    public Optional<ReportKind> forMode(MessageMode mode) {
        return switch (mode) {
            case BUG -> get(ReportType.BUG);
            case FEATURE -> get(ReportType.FEATURE);
            case COMPLAINT -> get(ReportType.COMPLAINT);
            case ASK -> Optional.empty();
        };
    }

    /** In the order of {@link ReportType}, for the tiles of the widget. */
    public List<ReportKind> all() {
        return byType.values().stream().sorted(Comparator.comparing(ReportKind::type)).toList();
    }
}
