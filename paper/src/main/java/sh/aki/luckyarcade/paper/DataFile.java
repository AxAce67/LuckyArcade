package sh.aki.luckyarcade.paper;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

final class DataFile {
    private DataFile() {}

    static YamlConfiguration read(File file, String section) {
        YamlConfiguration yaml = new YamlConfiguration();
        if (Files.notExists(file.toPath())) return yaml;
        try {
            yaml.load(file);
            if (!yaml.contains(section)) throw new IllegalStateException("Missing " + section + " in " + file);
            return yaml;
        } catch (IOException | InvalidConfigurationException e) {
            throw new IllegalStateException("Cannot load " + file + ". Original left untouched.", e);
        }
    }

    static void write(YamlConfiguration yaml, File file) throws IOException {
        File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
        yaml.save(tmp);
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
