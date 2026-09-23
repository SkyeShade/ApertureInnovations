package net.mistersecret312.aperture_innovations.data.antline.graph;
import java.util.UUID;
import net.minecraft.nbt.*;

public record AntlineEdge(UUID id, UUID from, int fromPort, UUID to, int toPort, String channel, SurfacePath path, AntlineStyle style, boolean fromAutomatic, boolean toAutomatic)
{
    public AntlineEdge(UUID id, UUID from, int fromPort, UUID to, int toPort, String channel, SurfacePath path, AntlineStyle style) {
        this(id,from,fromPort,to,toPort,channel,path,style,true,true);
    }
    public AntlineEdge { if (channel.isBlank() || channel.length() > 64) throw new IllegalArgumentException("Invalid channel"); }
    public CompoundTag save() {
        CompoundTag t = new CompoundTag(); t.putUUID("id", id); t.putUUID("from", from); t.putUUID("to", to);
        t.putInt("from_port", fromPort); t.putInt("to_port", toPort); t.putString("channel", channel);
        t.putBoolean("from_automatic",fromAutomatic); t.putBoolean("to_automatic",toAutomatic);
        t.put("path", path.save()); t.put("style", style.save()); return t;
    }
    public static AntlineEdge load(CompoundTag t) {
        return new AntlineEdge(t.getUUID("id"),t.getUUID("from"),t.getInt("from_port"),t.getUUID("to"),t.getInt("to_port"),t.getString("channel"),SurfacePath.load(t.getList("path",Tag.TAG_COMPOUND)),AntlineStyle.load(t.getCompound("style")),!t.contains("from_automatic") || t.getBoolean("from_automatic"),!t.contains("to_automatic") || t.getBoolean("to_automatic"));
    }
}
