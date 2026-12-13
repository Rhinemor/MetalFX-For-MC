package metalfx;

// Resolve through the loader before Mixin starts transforming Minecraft classes.
enum GameVersion {
    v262, v263, v264;

    static final GameVersion CURRENT = switch (LoaderPaths.minecraftVersion()) {
        case "26.2" -> v262;
        case "26.3" -> v263;
        case "26.4" -> v264;
        default -> throw new IllegalStateException("Unsupported Minecraft version " + LoaderPaths.minecraftVersion());
    };
}
