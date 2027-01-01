package top.ithink537.civic;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;
import org.bukkit.command.CommandExecutor;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.Listener;

/** Each module owns a separate configuration. Never merge a stale legacy copy on restart. */
abstract class CivicModule implements Listener, CommandExecutor {
    final Civic plugin;
    private final Path file;
    private final YamlConfiguration config = new YamlConfiguration();

    CivicModule(Civic plugin, String legacy, String filename) {
        this.plugin = plugin;
        Path folder = plugin.getDataFolder().toPath();
        file = folder.resolve(filename);
        Path old = folder.resolveSibling(legacy).resolve("config.yml");
        try {
            if (Files.notExists(file)) {
                if (Files.exists(old)) {
                    Files.copy(old, file);
                    getLogger().info("Imported " + legacy + " configuration into " + filename);
                } else {
                    plugin.saveResource(filename, false);
                }
            }
            config.load(file.toFile());
        } catch (IOException | InvalidConfigurationException ex) {
            throw new IllegalStateException("Cannot load " + file, ex);
        }
    }
    final YamlConfiguration getConfig() { return config; }
    final Logger getLogger() { return plugin.getLogger(); }
    final void saveConfig() {
        try { config.save(file.toFile()); }
        catch (IOException ex) { throw new IllegalStateException("Cannot save " + file, ex); }
    }
}
