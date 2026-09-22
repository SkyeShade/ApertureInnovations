package net.mistersecret312.aperture_innovations.data.antline.graph;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;

public final class AntlineGraph
{
    public static final int SCHEMA = 1;
    private final UUID id;
    private final ResourceLocation dimension;
    private long revision;
    private final Map<UUID, AntlineNode> nodes = new LinkedHashMap<>();
    private final Map<UUID, AntlineEdge> edges = new LinkedHashMap<>();
    public AntlineGraph(UUID id, ResourceLocation dimension) { this.id = id; this.dimension = dimension; }
    public UUID id() { return id; }
    public ResourceLocation dimension() { return dimension; }
    public long revision() { return revision; }
    public Map<UUID,AntlineNode> nodes() { return Collections.unmodifiableMap(nodes); }
    public Map<UUID,AntlineEdge> edges() { return Collections.unmodifiableMap(edges); }
    public void connect(AntlineNode from, AntlineNode to, AntlineEdge edge) {
        if (!edge.from().equals(from.id()) || !edge.to().equals(to.id())) throw new IllegalArgumentException("Endpoint IDs");
        from.port(edge.fromPort()); to.port(edge.toPort());
        if (!edge.path().points().getFirst().equals(from.point()) || !edge.path().points().getLast().equals(to.point())) throw new IllegalArgumentException("Endpoint geometry");
        nodes.put(from.id(), from); nodes.put(to.id(), to); edges.put(edge.id(), edge); revision++;
    }
    public void replaceNode(AntlineNode node) {
        if (!nodes.containsKey(node.id())) throw new IllegalArgumentException("Missing node");
        for (AntlineEdge e : edges.values()) { if (e.from().equals(node.id())) node.port(e.fromPort()); if (e.to().equals(node.id())) node.port(e.toPort()); }
        nodes.put(node.id(), node); revision++;
    }
    public void replaceEdge(AntlineEdge edge) {
        if (!edges.containsKey(edge.id())) throw new IllegalArgumentException("Missing edge");
        edges.put(edge.id(), edge); revision++;
    }
    public void removeEdge(UUID id) {
        if (edges.remove(id) == null) return;
        nodes.keySet().removeIf(n -> edges.values().stream().noneMatch(e -> e.from().equals(n) || e.to().equals(n)));
        revision++;
    }
    public void splitEdge(UUID id, List<AntlineNode> junctions) {
        AntlineEdge edge = edges.get(id);
        if (edge == null) throw new IllegalArgumentException("Missing edge to split");
        TreeMap<Integer,AntlineNode> cuts = new TreeMap<>();
        for (AntlineNode node : junctions) {
            int index = edge.path().points().indexOf(node.point());
            if (index <= 0 || index >= edge.path().points().size()-1) throw new IllegalArgumentException("Invalid split");
            cuts.put(index,node);
        }
        UUID from = edge.from(); int fromPort = edge.fromPort(), start = 0;
        List<AntlineEdge> replacements = new ArrayList<>();
        for (var cut : cuts.entrySet()) {
            AntlineNode node = cut.getValue();
            replacements.add(new AntlineEdge(start == 0 ? id : UUID.randomUUID(),from,fromPort,node.id(),0,edge.channel(),
                    new SurfacePath(edge.path().points().subList(start,cut.getKey()+1)),edge.style()));
            from = node.id(); fromPort = 0; start = cut.getKey();
        }
        replacements.add(new AntlineEdge(UUID.randomUUID(),from,fromPort,edge.to(),edge.toPort(),edge.channel(),
                new SurfacePath(edge.path().points().subList(start,edge.path().points().size())),edge.style()));
        junctions.forEach(n -> nodes.put(n.id(),n)); edges.remove(id); replacements.forEach(e -> edges.put(e.id(),e)); revision++;
    }
    public CompoundTag save() {
        CompoundTag t = new CompoundTag(); t.putInt("schema",SCHEMA); t.putUUID("id",id); t.putString("dimension",dimension.toString()); t.putLong("revision",revision);
        ListTag ns = new ListTag(), es = new ListTag(); nodes.values().forEach(n -> ns.add(n.save())); edges.values().forEach(e -> es.add(e.save()));
        t.put("nodes",ns); t.put("edges",es); return t;
    }
    public static AntlineGraph load(CompoundTag t) {
        if (t.getInt("schema") != SCHEMA) throw new IllegalArgumentException("Unsupported Antline schema");
        AntlineGraph g = new AntlineGraph(t.getUUID("id"),ResourceLocation.parse(t.getString("dimension")));
        for (Tag value : t.getList("nodes",Tag.TAG_COMPOUND)) { AntlineNode n = AntlineNode.load((CompoundTag)value); g.nodes.put(n.id(),n); }
        for (Tag value : t.getList("edges",Tag.TAG_COMPOUND)) {
            AntlineEdge e = AntlineEdge.load((CompoundTag)value);
            AntlineNode from = g.nodes.get(e.from()), to = g.nodes.get(e.to());
            if (from == null || to == null) throw new IllegalArgumentException("Dangling Antline edge");
            g.connect(from,to,e);
        }
        g.revision = t.getLong("revision"); return g;
    }
}
