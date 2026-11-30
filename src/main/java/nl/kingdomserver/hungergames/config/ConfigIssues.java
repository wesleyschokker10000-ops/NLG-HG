package nl.kingdomserver.hungergames.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.logging.Logger;

/**
 * Verzamelt fouten in configuratiebestanden. Elke fout wordt gelogd en de plugin
 * valt terug op een veilige standaardwaarde in plaats van te crashen.
 */
public final class ConfigIssues {

    private final Logger logger;
    private final List<String> issues = new ArrayList<>();

    public ConfigIssues(Logger logger) {
        this.logger = logger;
    }

    public static ConfigIssues silent() {
        return new ConfigIssues(null);
    }

    public void warn(String file, String path, String message) {
        String line = file + " -> '" + path + "': " + message;
        issues.add(line);
        if (logger != null) {
            logger.warning("Configuratiefout in " + line);
        }
    }

    public List<String> all() {
        return Collections.unmodifiableList(issues);
    }

    public int count() {
        return issues.size();
    }

    public boolean isEmpty() {
        return issues.isEmpty();
    }
}
