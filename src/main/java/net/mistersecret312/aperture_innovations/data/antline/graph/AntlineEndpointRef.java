package net.mistersecret312.aperture_innovations.data.antline.graph;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/** A stable device address; never retains a live block entity. */
public record AntlineEndpointRef(ResourceLocation dimension, BlockPos position, Direction face, String port)
{
    /** One named device port can be reached from several surface faces. */
    public record DeviceAddress(ResourceLocation dimension, BlockPos position, String port) {}
    public DeviceAddress deviceAddress() { return new DeviceAddress(dimension,position,port); }
    public AntlineEndpointRef { position = position.immutable(); }
    public CompoundTag save() {
        CompoundTag t = new CompoundTag(); t.putString("dimension", dimension.toString()); t.putLong("pos", position.asLong());
        t.putString("face", face.getName()); t.putString("port", port); return t;
    }
    public static AntlineEndpointRef load(CompoundTag t) {
        Direction face = Direction.byName(t.getString("face"));
        if (face == null) throw new IllegalArgumentException("Invalid endpoint face");
        return new AntlineEndpointRef(ResourceLocation.parse(t.getString("dimension")), BlockPos.of(t.getLong("pos")), face, t.getString("port"));
    }
}
