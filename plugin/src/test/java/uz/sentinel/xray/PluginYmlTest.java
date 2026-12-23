package uz.sentinel.xray;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 3.0.0 layout: Folia flag, /sax, sentinel.ax.* permissions with the old names as parents, config header. */
class PluginYmlTest {
    private static YamlConfiguration load(String file, char separator) {
        YamlConfiguration y = new YamlConfiguration();
        y.options().pathSeparator(separator);
        try (var in = new InputStreamReader(Objects.requireNonNull(PluginYmlTest.class.getResourceAsStream("/" + file)), StandardCharsets.UTF_8)) {
            y.load(in);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        return y;
    }

    @Test
    void foliaCommandAndPermissions() {
        YamlConfiguration y = load("plugin.yml", '/');
        assertTrue(y.getBoolean("folia-supported"));
        assertTrue(y.isConfigurationSection("commands/sax"));
        for (String a : new String[] {"help", "version", "reload", "status", "apply", "stats", "testflag", "alerts", "bypass"}) {
            assertTrue(y.isConfigurationSection("permissions/sentinel.ax." + a), a);
            assertTrue(y.getBoolean("permissions/sentinel.ax.admin/children/sentinel.ax." + a)
                    || "false".equals(String.valueOf(y.get("permissions/sentinel.ax." + a + "/default"))), a);
        }
        assertTrue(y.getBoolean("permissions/sentinelaxray.admin/children/sentinel.ax.admin"), "sentinelaxray.admin");
        assertTrue(y.getBoolean("permissions/sentinelaxray.alerts/children/sentinel.ax.alerts"), "sentinelaxray.alerts");
        assertTrue(y.getBoolean("permissions/sentinelaxray.bypass/children/sentinel.ax.bypass"), "sentinelaxray.bypass");
    }

    /** Seeing every ore is an advantage in the game: nobody has it (op, admin, old name) unless it is given. */
    @Test
    void bypassIsNeverIncluded() {
        YamlConfiguration y = load("plugin.yml", '/');
        for (String name : new String[] {"sentinel.ax.bypass", "sentinelaxray.bypass"}) {
            assertEquals("false", String.valueOf(y.get("permissions/" + name + "/default")), name);
        }
        for (String name : y.getConfigurationSection("permissions").getKeys(false)) {
            if (name.equals("sentinelaxray.bypass")) continue;
            org.junit.jupiter.api.Assertions.assertFalse(y.contains("permissions/" + name + "/children/sentinel.ax.bypass"), name);
        }
    }

    @Test
    void configHeader() {
        YamlConfiguration c = load("config.yml", '.');
        assertEquals(3, c.getInt("config-version"));
        assertTrue(c.contains("debug"));
        assertTrue(c.getString("messages.prefix").contains("SentinelAX-ray"));
        assertTrue(c.contains("messages.no-permission"));
    }
}
