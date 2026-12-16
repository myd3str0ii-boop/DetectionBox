package fr.detectionbox;

import net.minecraftforge.common.ForgeConfigSpec;

public final class Config {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.DoubleValue DISTANCE, SCALE;
    public static final ForgeConfigSpec.ConfigValue<String> COLOR;
    public static final ForgeConfigSpec.BooleanValue SHOW_NAME, INCLUDE_PLAYERS;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        DISTANCE = b.comment("Distance d'affichage en blocs").defineInRange("distance", 15.0, 1.0, 64.0);
        SCALE = b.comment("Taille du texte et épaisseur du trait").defineInRange("scale", 1.0, 0.5, 3.0);
        COLOR = b.comment("Couleur au format #RRGGBB").define("color", "#3CFF3C");
        SHOW_NAME = b.define("showName", true);
        INCLUDE_PLAYERS = b.comment("Encadrer aussi les autres joueurs").define("includePlayers", false);
        SPEC = b.build();
    }

    /** Couleur opaque au format ARGB ; vert si la valeur est invalide. */
    public static int color() {
        String s = COLOR.get().replace("#", "");
        if (s.matches("[0-9a-fA-F]{6}")) return 0xFF000000 | Integer.parseInt(s, 16);
        return 0xFF3CFF3C;
    }
}
