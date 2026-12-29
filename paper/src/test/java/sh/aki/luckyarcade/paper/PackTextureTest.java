package sh.aki.luckyarcade.paper;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PackTextureTest {
    @Test
    void itemTexturesPreserveFourMipLevelsInTheSharedAtlas() throws IOException {
        var root = Path.of("src/main/resources/pack/assets/luckyarcade/textures/item");
        try (var files = Files.walk(root)) {
            var textures = files.filter(path -> path.toString().endsWith(".png")).toList();
            assertFalse(textures.isEmpty());
            for (var path : textures) {
                var image = ImageIO.read(path.toFile());
                assertNotNull(image, path.toString());
                assertEquals(0, image.getWidth() % 16, path + " width");
                assertEquals(0, image.getHeight() % 16, path + " height");
            }
        }
    }
}
