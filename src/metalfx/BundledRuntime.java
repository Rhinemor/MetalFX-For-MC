package metalfx;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;
import net.neoforged.fml.loading.FMLPaths;

final class BundledRuntime {
    static final String LOADER = "libvulkan.1.dylib";
    static final String DRIVER = "libvulkan_kosmickrisp.dylib";
    static final String INTEROP = "libMinecraftMetalFx.dylib";
    static final String ICD = "icd.json";
    private static final String RESOURCE = "/metalfx-native/macos-arm64/";
    private static final List<String> FILES = List.of(LOADER, DRIVER, INTEROP, ICD);

    private BundledRuntime() {}

    static Path ensureExtracted() throws IOException {
        var manifest = new Properties();
        try (var stream = resource("checksum.properties")) {
            manifest.load(stream);
        }
        String id = manifest.getProperty("id");
        if (id == null || !id.matches("[0-9a-f]{24}")) throw new IOException("Invalid MetalFX runtime identifier");
        Path root = FMLPaths.GAMEDIR.get().toAbsolutePath().resolve(".metalfx/macos-arm64-" + id);
        Files.createDirectories(root);
        for (String file : FILES) {
            Path target = root.resolve(file);
            String expected = manifest.getProperty(file);
            if (expected == null) throw new IOException("Missing MetalFX runtime checksum for " + file);
            if (Files.isRegularFile(target)) {
                try (var existing = Files.newInputStream(target)) {
                    if (expected.equals(digest(existing))) continue;
                }
            }
            Path temp = Files.createTempFile(root, file, ".tmp");
            try {
                try (var stream = resource(file)) {
                    Files.copy(stream, temp, StandardCopyOption.REPLACE_EXISTING);
                }
                try (var extracted = Files.newInputStream(temp)) {
                    if (!expected.equals(digest(extracted))) throw new IOException("Invalid MetalFX runtime file " + file);
                }
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        }
        return root;
    }

    private static InputStream resource(String name) throws IOException {
        InputStream input = BundledRuntime.class.getResourceAsStream(RESOURCE + name);
        if (input == null) throw new IOException("Missing MetalFX runtime resource " + name);
        return input;
    }

    private static String digest(InputStream input) throws IOException {
        try {
            var sha256 = MessageDigest.getInstance("SHA-256");
            var checked = new DigestInputStream(input, sha256);
            checked.transferTo(java.io.OutputStream.nullOutputStream());
            return HexFormat.of().formatHex(sha256.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
