package net.mistersecret312.aperture_innovations.data.antline.graph;
import java.util.*;
import net.mistersecret312.aperture_innovations.antline.AntlineRedstoneRole;
import net.minecraft.nbt.*;

public record AntlineNode(UUID id, SurfacePoint point, Kind kind, List<Port> ports,
                          String channel, int threshold, boolean inverted, AntlineEndpointRef endpoint, AntlineRedstoneRole redstoneRole)
{
    public AntlineNode(UUID id, SurfacePoint point, Kind kind, List<Port> ports, String channel,
                       int threshold, boolean inverted, AntlineEndpointRef endpoint) {
        this(id,point,kind,ports,channel,threshold,inverted,endpoint,AntlineRedstoneRole.NONE);
    }
    public AntlineNode withRedstoneRole(AntlineRedstoneRole role) {
        return new AntlineNode(id,point,kind,ports,channel,threshold,inverted,endpoint,role);
    }
    public enum Kind { JUNCTION, ENDPOINT, AND, OR, XOR, THRESHOLD, CROSSOVER }
    public enum Role { PASSIVE, INPUT, OUTPUT }
    public record Port(int index, int group, Role role) {}
    public AntlineNode {
        ports = List.copyOf(ports);
        if (ports.isEmpty() || ports.size() > 4 || ports.stream().map(Port::index).distinct().count() != ports.size()
                || ports.stream().anyMatch(p -> p.index < 0 || p.index > 3 || p.group < 0 || p.group > 3))
            throw new IllegalArgumentException("Invalid ports");
        if (channel.isBlank() || channel.length() > 64) throw new IllegalArgumentException("Invalid channel");
        threshold = Math.clamp(threshold, 1, 15);
    }
    public boolean gate() { return kind != Kind.JUNCTION && kind != Kind.ENDPOINT && kind != Kind.CROSSOVER; }
    public Port port(int index) { return ports.stream().filter(p -> p.index == index).findFirst().orElseThrow(() -> new IllegalArgumentException("Missing port")); }
    public int outputPort() { return firstPort(Role.OUTPUT); }
    public int inputPort() { return firstPort(Role.INPUT); }
    private int firstPort(Role role) {
        return ports.stream().filter(p -> p.role() == role).mapToInt(Port::index).min()
                .orElseThrow(() -> new IllegalArgumentException("Missing " + role + " port"));
    }
    public static List<Port> ports(Kind kind) {
        if (kind == Kind.CROSSOVER) return List.of(new Port(0,0,Role.PASSIVE), new Port(1,1,Role.PASSIVE), new Port(2,0,Role.PASSIVE), new Port(3,1,Role.PASSIVE));
        if (kind == Kind.ENDPOINT) return List.of(new Port(0,0,Role.INPUT), new Port(3,3,Role.OUTPUT));
        if (kind == Kind.JUNCTION) return List.of(new Port(0,0,Role.PASSIVE), new Port(1,0,Role.PASSIVE), new Port(2,0,Role.PASSIVE), new Port(3,0,Role.PASSIVE));
        return List.of(new Port(0,0,Role.INPUT), new Port(1,1,Role.INPUT), new Port(2,2,Role.INPUT), new Port(3,3,Role.OUTPUT));
    }
    public CompoundTag save() {
        CompoundTag t = new CompoundTag(); t.putUUID("id", id); t.put("point", point.save()); t.putString("kind", kind.name());
        t.putString("redstone_role",redstoneRole.name());
        t.putString("channel", channel); t.putInt("threshold", threshold); t.putBoolean("inverted", inverted);
        if (endpoint != null) t.put("endpoint", endpoint.save());
        ListTag ps = new ListTag(); for (Port p : ports) { CompoundTag pt = new CompoundTag(); pt.putInt("index", p.index); pt.putInt("group", p.group); pt.putString("role", p.role.name()); ps.add(pt); }
        t.put("ports", ps); return t;
    }
    public static AntlineNode load(CompoundTag t) {
        List<Port> ps = new ArrayList<>(); for (Tag tag : t.getList("ports", Tag.TAG_COMPOUND)) { CompoundTag p = (CompoundTag)tag; ps.add(new Port(p.getInt("index"),p.getInt("group"),Role.valueOf(p.getString("role")))); }
        return new AntlineNode(t.getUUID("id"), SurfacePoint.load(t.getCompound("point")), Kind.valueOf(t.getString("kind")), ps,
                t.getString("channel"), t.getInt("threshold"), t.getBoolean("inverted"), t.contains("endpoint") ? AntlineEndpointRef.load(t.getCompound("endpoint")) : null,AntlineRedstoneRole.load(t.getString("redstone_role")));
    }
}
