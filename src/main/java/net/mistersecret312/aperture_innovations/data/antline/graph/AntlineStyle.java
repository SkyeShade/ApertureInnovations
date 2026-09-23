package net.mistersecret312.aperture_innovations.data.antline.graph;
import net.minecraft.nbt.CompoundTag;

public record AntlineStyle(int idleColor, int activeColor, int alpha, boolean defaultColors)
{
    public static final AntlineStyle DEFAULT = new AntlineStyle(0x48b9df, 0xffb62b, 255, true);
    public AntlineStyle { alpha = Math.clamp(alpha, 0, 255); }
    public CompoundTag save() {
        CompoundTag t = new CompoundTag(); t.putInt("idle", idleColor); t.putInt("active", activeColor);
        t.putInt("alpha", alpha); t.putBoolean("defaults", defaultColors); return t;
    }
    public static AntlineStyle load(CompoundTag t) {
        return new AntlineStyle(t.getInt("idle"), t.getInt("active"), t.getInt("alpha"), t.getBoolean("defaults"));
    }
}
