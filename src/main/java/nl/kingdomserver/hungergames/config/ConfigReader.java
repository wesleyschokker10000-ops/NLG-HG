package nl.kingdomserver.hungergames.config;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Getypeerde, gevalideerde toegang tot een configuratiesectie.
 * Ongeldige waarden worden gemeld via {@link ConfigIssues} en vervangen door de standaard.
 */
public final class ConfigReader {

    private final ConfigurationSection root;
    private final String file;
    private final ConfigIssues issues;

    public ConfigReader(ConfigurationSection root, String file, ConfigIssues issues) {
        this.root = root;
        this.file = file;
        this.issues = issues;
    }

    public ConfigIssues issues() {
        return issues;
    }

    public String file() {
        return file;
    }

    public ConfigurationSection root() {
        return root;
    }

    public ConfigReader child(String path) {
        ConfigurationSection section = root.getConfigurationSection(path);
        if (section == null) {
            section = root.createSection(path);
        }
        return new ConfigReader(section, file, issues);
    }

    private String full(String path) {
        String base = root.getCurrentPath();
        return base == null || base.isEmpty() ? path : base + "." + path;
    }

    public int integer(String path, int def, int min, int max) {
        if (!root.contains(path)) {
            return def;
        }
        Object raw = root.get(path);
        if (!(raw instanceof Number number) || number.doubleValue() != Math.rint(number.doubleValue())) {
            issues.warn(file, full(path), "verwacht een geheel getal, kreeg '" + raw + "'. Standaard " + def + " wordt gebruikt.");
            return def;
        }
        int value = number.intValue();
        if (value < min || value > max) {
            issues.warn(file, full(path), "waarde " + value + " valt buiten " + min + ".." + max + ". Standaard " + def + " wordt gebruikt.");
            return def;
        }
        return value;
    }

    public double decimal(String path, double def, double min, double max) {
        if (!root.contains(path)) {
            return def;
        }
        Object raw = root.get(path);
        if (!(raw instanceof Number number)) {
            issues.warn(file, full(path), "verwacht een getal, kreeg '" + raw + "'. Standaard " + def + " wordt gebruikt.");
            return def;
        }
        double value = number.doubleValue();
        if (value < min || value > max) {
            issues.warn(file, full(path), "waarde " + value + " valt buiten " + min + ".." + max + ". Standaard " + def + " wordt gebruikt.");
            return def;
        }
        return value;
    }

    public boolean bool(String path, boolean def) {
        if (!root.contains(path)) {
            return def;
        }
        Object raw = root.get(path);
        if (!(raw instanceof Boolean value)) {
            issues.warn(file, full(path), "verwacht true of false, kreeg '" + raw + "'. Standaard " + def + " wordt gebruikt.");
            return def;
        }
        return value;
    }

    public String string(String path, String def) {
        if (!root.contains(path)) {
            return def;
        }
        Object raw = root.get(path);
        if (raw == null || raw instanceof ConfigurationSection || raw instanceof List<?>) {
            issues.warn(file, full(path), "verwacht tekst. Standaard '" + def + "' wordt gebruikt.");
            return def;
        }
        return String.valueOf(raw);
    }

    public <E extends Enum<E>> E enumValue(String path, Class<E> type, E def) {
        String raw = string(path, def.name());
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            List<String> allowed = new ArrayList<>();
            for (E constant : type.getEnumConstants()) {
                allowed.add(constant.name());
            }
            issues.warn(file, full(path), "onbekende waarde '" + raw + "', kies uit " + allowed + ". Standaard " + def + " wordt gebruikt.");
            return def;
        }
    }

    public List<String> stringList(String path, List<String> def) {
        if (!root.contains(path)) {
            return def;
        }
        if (!root.isList(path)) {
            issues.warn(file, full(path), "verwacht een lijst. Standaard wordt gebruikt.");
            return def;
        }
        List<String> result = new ArrayList<>();
        for (Object entry : root.getList(path, List.of())) {
            if (entry != null) {
                result.add(String.valueOf(entry));
            }
        }
        return result;
    }

    public List<Integer> intList(String path, List<Integer> def, int min, int max) {
        if (!root.contains(path)) {
            return def;
        }
        if (!root.isList(path)) {
            issues.warn(file, full(path), "verwacht een lijst met getallen. Standaard wordt gebruikt.");
            return def;
        }
        List<Integer> result = new ArrayList<>();
        for (Object entry : root.getList(path, List.of())) {
            if (entry instanceof Number number && number.intValue() >= min && number.intValue() <= max) {
                result.add(number.intValue());
            } else {
                issues.warn(file, full(path), "ongeldige waarde '" + entry + "' wordt overgeslagen.");
            }
        }
        return result;
    }

    public List<Map<?, ?>> mapList(String path) {
        if (!root.contains(path)) {
            return List.of();
        }
        if (!root.isList(path)) {
            issues.warn(file, full(path), "verwacht een lijst.");
            return List.of();
        }
        return root.getMapList(path);
    }

    public void warn(String path, String message) {
        issues.warn(file, full(path), message);
    }
}
