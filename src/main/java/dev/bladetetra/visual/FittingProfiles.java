package dev.bladetetra.visual;

/** Visual shape, derived from installed Tetra module IDs. No extra item data. */
public record FittingProfiles(Habaki habaki, Kashira kashira) {
    public static final FittingProfiles DEFAULT = new FittingProfiles(Habaki.BASIC, Kashira.SIMPLE);

    public enum Habaki { BASIC, PRECISION, REINFORCED }
    public enum Kashira { SIMPLE, LIGHT, HEAVY, SOCKET }

    public static FittingProfiles fromModules(String habaki, String kashira) {
        Habaki collar = switch (habaki) {
            case "slashblade/precision_habaki" -> Habaki.PRECISION;
            case "slashblade/reinforced_habaki" -> Habaki.REINFORCED;
            default -> Habaki.BASIC;
        };
        Kashira cap = switch (kashira) {
            case "slashblade/light_kashira" -> Kashira.LIGHT;
            case "slashblade/heavy_kashira" -> Kashira.HEAVY;
            case "slashblade/socket_kashira" -> Kashira.SOCKET;
            default -> Kashira.SIMPLE;
        };
        return collar == Habaki.BASIC && cap == Kashira.SIMPLE ? DEFAULT : new FittingProfiles(collar, cap);
    }

    public String key() { return habaki.name() + '/' + kashira.name(); }
}
