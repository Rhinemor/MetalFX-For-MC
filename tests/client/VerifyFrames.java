import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import javax.imageio.ImageIO;

// Run against captures taken just before vkQueuePresentKHR. The camera must
// be moving for the pair comparison, as it is in the smoke client at tick 60.
public final class VerifyFrames {
    private static BufferedImage load(Path dir, String name) throws Exception {
        var image = ImageIO.read(dir.resolve(name + ".png").toFile());
        if (image == null) throw new IllegalStateException("Unreadable capture " + dir + "/" + name);
        return image;
    }

    private static void pair(Path dir) throws Exception {
        var real = load(dir, "real");
        var generated = load(dir, "generated");
        int width = real.getWidth();
        int height = real.getHeight();
        if (generated.getWidth() != width || generated.getHeight() != height)
            throw new IllegalStateException("Frame size mismatch " + dir);
        var realColors = new HashSet<Integer>();
        var generatedColors = new HashSet<Integer>();
        int changed = 0, sampled = 0;
        for (int y = 0; y < height; y += 5) {
            for (int x = 0; x < width; x += 5) {
                int a = real.getRGB(x, y), b = generated.getRGB(x, y);
                if (a != b) changed++;
                sampled++;
                realColors.add(a);
                generatedColors.add(b);
            }
        }
        if (Math.min(realColors.size(), generatedColors.size()) < 128 || changed == 0)
            throw new IllegalStateException("Blank or duplicate frame in " + dir);
        System.out.printf("%s %dx%d distinct colors %d/%d, changed samples %d/%d%n",
                dir.getFileName(), width, height, realColors.size(), generatedColors.size(), changed, sampled);
    }

    // The test mixin records only new glyph uploads within FontTexture.add.
    // Compare 16x16 monochrome cells against a GPU readback of that same atlas.
    private static void glyphs(Path dir, String stage) throws Exception {
        var atlases = new HashMap<String, BufferedImage>();
        int count = 0, damaged = 0, pixels = 0;
        boolean captured = false;
        for (String line : Files.readAllLines(dir.resolve("console.log"))) {
            if (line.contains("PROBE SNAP " + stage + " true")) {
                captured = true;
                break;
            }
            int marker = line.indexOf("GLYPH ");
            if (marker == -1) continue;
            var parts = line.substring(marker).split("\\s+");
            if (!parts[4].equals("16") || !parts[5].equals("16")
                    || !parts[9].contains("0") || !parts[9].contains("1")) continue;
            if (parts[9].length() != 256) throw new IllegalArgumentException("Invalid glyph");
            var id = parts[1];
            if (!id.matches("[0-9a-f]+")) throw new IllegalArgumentException("Invalid atlas");
            if (!atlases.containsKey(id)) atlases.put(id, load(dir, stage + "-atlas-" + id));
            var image = atlases.get(id);
            int x = Integer.parseInt(parts[2]), y = Integer.parseInt(parts[3]);
            int errors = 0;
            for (int i = 0; i < 256; i++) {
                int expected = parts[9].charAt(i) == '0' ? 0 : 0xffffff;
                if ((image.getRGB(x + i % 16, y + i / 16) & 0xffffff) != expected) errors++;
            }
            if (errors > 0) damaged++;
            pixels += errors;
            count++;
        }
        System.out.printf("%s %s %d/%d damaged glyphs, %d/%d pixel mismatches%n",
                dir.getFileName(), stage, damaged, count, pixels, count * 256);
        if (!captured || count == 0 || damaged > 0)
            throw new IllegalStateException("Missing capture, empty sample or corrupt glyphs in " + dir);
    }

    private static boolean magenta(int rgb) {
        return ((rgb >>> 16) & 255) > 240 && ((rgb >>> 8) & 255) < 20 && (rgb & 255) > 240;
    }

    // Only use with the original 1.20.1 setup: 854x480 points for the menu,
    // a 960x540 game window, Retina 2x and default GUI scale.
    private static void hud(Path dir) throws Exception {
        var menu = load(dir, "korean");
        var real = load(dir, "real");
        var generated = load(dir, "generated");
        if (menu.getWidth() != 1708 || menu.getHeight() != 960 || real.getWidth() != 1920
                || real.getHeight() != 1080 || generated.getWidth() != 1920 || generated.getHeight() != 1080)
            throw new IllegalArgumentException("Expected 1708x960 menu and 1920x1080 game");
        int bright = 0, changed = 0, pink = 0;
        for (int y = 380; y < 560; y++) {
            for (int x = 674; x < 1034; x++) {
                if (magenta(menu.getRGB(x, y))) pink++;
            }
        }
        for (int y = 850; y < 920; y++) {
            for (int x = 0; x < 1040; x++) {
                int a = real.getRGB(x, y), b = generated.getRGB(x, y);
                if (magenta(b)) pink++;
                if (((a >>> 16) & 255) > 228 && ((a >>> 8) & 255) > 228 && (a & 255) > 228) {
                    bright++;
                    if (a != b) changed++;
                }
            }
        }
        System.out.printf("%s chat %d/%d bright pixels changed, %d magenta pixels in chat and language row%n",
                dir.getFileName(), changed, bright, pink);
        if (bright < 5000 || changed != 0 || pink != 0) throw new IllegalStateException("HUD mismatch " + dir);
    }

    // A black world can still have a perfectly sharp HUD. Sample the scene
    // above the hotbar and chat, in daylight, before and after each toggle.
    private static void chimera(Path dir) throws Exception {
        int width = 0, height = 0;
        for (String stage : new String[]{"auto", "off", "on", "slider", "resize", "pack-off", "pack-on"}) {
            var image = load(dir, stage);
            int w = image.getWidth(), h = image.getHeight();
            if (width > 0 && (w != width || h != height) != stage.equals("resize"))
                throw new IllegalStateException("Unexpected window size at " + stage);
            width = w;
            height = h;
            var colors = new HashSet<Integer>();
            int lit = 0, samples = 0;
            for (int y = h / 8; y < 3 * h / 4; y += 3) {
                for (int x = w / 8; x < 7 * w / 8; x += 3) {
                    int color = image.getRGB(x, y) & 0xffffff;
                    colors.add(color);
                    if ((color & 0xf8f8f8) != 0) lit++;
                    samples++;
                }
            }
            if (colors.size() < 128 || lit * 10 < samples)
                throw new IllegalStateException("Blank world behind HUD at " + stage);
            System.out.printf("%s %dx%d distinct colors %d, lit samples %d/%d%n", stage, w, h, colors.size(), lit, samples);
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 2) throw new IllegalArgumentException("Expected pair|hud|chimera|settings|korean|languages|text and directories");
        for (int i = 1; i < args.length; i++) {
            if ("pair".equals(args[0])) pair(Path.of(args[i]));
            else if ("hud".equals(args[0])) hud(Path.of(args[i]));
            else if ("chimera".equals(args[0])) chimera(Path.of(args[i]));
            else glyphs(Path.of(args[i]), args[0]);
        }
    }
}
