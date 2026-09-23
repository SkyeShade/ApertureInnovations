package net.mistersecret312.aperture_innovations.antline;

/** Vanilla I/O is opt-in. Graph connections do not imply a vanilla contact. */
public enum AntlineRedstoneRole {
    NONE, INPUT, OUTPUT;

    public static AntlineRedstoneRole load(String value) {
        return value.isEmpty() ? NONE : valueOf(value);
    }

    public String label() {
        return switch (this) {
            case NONE -> "No redstone I/O";
            case INPUT -> "Redstone Input";
            case OUTPUT -> "Redstone Output";
        };
    }
}
