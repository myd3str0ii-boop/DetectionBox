package fr.detectionbox;

import net.minecraftforge.common.ForgeConfigSpec;

public final class Config {
    public enum Mode {
        DETECTION_BOX("Detection box", true, false),
        BODY_TRACKING("Body tracking", false, true),
        BOTH("Les deux", true, true);

        public final String label;
        public final boolean box, tracking;

        Mode(String label, boolean box, boolean tracking) {
            this.label = label;
            this.box = box;
            this.tracking = tracking;
        }
    }

    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.EnumValue<Mode> MODE;
    public static final ForgeConfigSpec.DoubleValue DISTANCE, TRACKING_DISTANCE, SCALE;
    public static final ForgeConfigSpec.ConfigValue<String> COLOR, TRACKING_COLOR, JOINT_COLOR;
    public static final ForgeConfigSpec.BooleanValue SHOW_NAME, INCLUDE_PLAYERS;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        MODE = b.comment("Effet affiché").defineEnum("mode", Mode.BOTH);
        DISTANCE = b.comment("Distance de la detection box, en blocs").defineInRange("distance", 15.0, 1.0, 64.0);
        TRACKING_DISTANCE = b.comment("Distance du body tracking, en blocs").defineInRange("trackingDistance", 15.0, 1.0, 64.0);
        SCALE = b.comment("Taille du texte et épaisseur des traits").defineInRange("scale", 1.0, 0.5, 3.0);
        COLOR = b.comment("Couleur de la box, #RRGGBB").define("color", "#3CFF3C");
        TRACKING_COLOR = b.comment("Couleur des bâtons, #RRGGBB").define("trackingColor", "#3CFF3C");
        JOINT_COLOR = b.comment("Couleur des articulations, #RRGGBB").define("jointColor", "#FFFFFF");
        SHOW_NAME = b.define("showName", true);
        INCLUDE_PLAYERS = b.comment("Appliquer aussi aux autres joueurs").define("includePlayers", false);
        SPEC = b.build();
    }

    /** Couleur opaque ARGB ; vert si la valeur est invalide. */
    public static int color(ForgeConfigSpec.ConfigValue<String> value) {
        String s = value.get().replace("#", "");
        if (s.matches("[0-9a-fA-F]{6}")) return 0xFF000000 | Integer.parseInt(s, 16);
        return 0xFF3CFF3C;
    }
}
