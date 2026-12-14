import java.nio.file.Path;
import java.util.Map;
import net.fabricmc.mappingio.MappingReader;
import net.fabricmc.mappingio.MappingWriter;
import net.fabricmc.mappingio.adapter.MappingNsRenamer;
import net.fabricmc.mappingio.adapter.MappingSourceNsSwitch;
import net.fabricmc.mappingio.format.MappingFormat;
import net.fabricmc.mappingio.tree.MemoryMappingTree;

// Join named, official and intermediary (or SRG) namespaces locally.
// Neither the client nor Mojang's mapping data is bundled with MetalFX.
public final class Mappings {
    public static void main(String[] args) throws Exception {
        if (args.length != 3)
            throw new IllegalArgumentException("Expected loader mappings, Mojang client mappings and output file");
        var tree = new MemoryMappingTree();
        MappingReader.read(Path.of(args[0]), new MappingNsRenamer(tree, Map.of("left", "official", "right", "srg")));
        var mojang = Path.of(args[1]);
        var names = MappingReader.getNamespaces(mojang);
        var visitor = new MappingNsRenamer(tree, Map.of(names.get(0), "named", names.get(1), "official"));
        MappingReader.read(mojang, new MappingSourceNsSwitch(visitor, names.get(1), true));
        try (var writer = MappingWriter.create(Path.of(args[2]), MappingFormat.TINY_2_FILE)) {
            tree.accept(writer);
        }
    }
}
