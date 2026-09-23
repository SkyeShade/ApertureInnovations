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
    private final Set<AntlineEndpointRef> pendingDisconnects = new LinkedHashSet<>();
    public AntlineGraph(UUID id, ResourceLocation dimension) { this.id = id; this.dimension = dimension; }
    public UUID id() { return id; }
    public ResourceLocation dimension() { return dimension; }
    public long revision() { return revision; }
    public Map<UUID,AntlineNode> nodes() { return Collections.unmodifiableMap(nodes); }
    public Map<UUID,AntlineEdge> edges() { return Collections.unmodifiableMap(edges); }
    public Set<AntlineEndpointRef> pendingDisconnects() { return Collections.unmodifiableSet(pendingDisconnects); }
    public void acknowledgeDisconnect(AntlineEndpointRef ref) { pendingDisconnects.remove(ref); }
    public void connect(AntlineNode from, AntlineNode to, AntlineEdge edge) {
        if (!edge.from().equals(from.id()) || !edge.to().equals(to.id())) throw new IllegalArgumentException("Endpoint IDs");
        from.port(edge.fromPort()); to.port(edge.toPort());
        if (!edge.path().points().getFirst().equals(from.point()) || !edge.path().points().getLast().equals(to.point())) throw new IllegalArgumentException("Endpoint geometry");
        nodes.put(from.id(), from); nodes.put(to.id(), to); edges.put(edge.id(), edge); revision++;
        pendingDisconnects.remove(from.endpoint()); pendingDisconnects.remove(to.endpoint());
    }
    public void replaceNode(AntlineNode node) {
        if (!nodes.containsKey(node.id())) throw new IllegalArgumentException("Missing node");
        AntlineNode previous = nodes.get(node.id());
        // Converting a drawn junction into a gate must also expose its outgoing wire as an output.
        // Prepare the entire remap before mutation, so a gate with too many inputs is rejected atomically.
        if (previous.kind() == AntlineNode.Kind.JUNCTION && node.gate()) {
            Map<UUID,AntlineEdge> remapped = new LinkedHashMap<>();
            int input = 0;
            for (AntlineEdge edge : edges.values()) {
                boolean from = edge.from().equals(node.id()), to = edge.to().equals(node.id());
                if (!from && !to) continue;
                if (from && to) throw new IllegalArgumentException("Disconnect the junction loop before converting to a gate");
                AntlineNode other = nodes.get(from ? edge.to() : edge.from());
                AntlineNode.Role role = other.port(from ? edge.toPort() : edge.fromPort()).role();
                boolean incoming = role == AntlineNode.Role.OUTPUT || role == AntlineNode.Role.PASSIVE && to;
                int port = incoming ? input++ : 3;
                if (input > 3) throw new IllegalArgumentException("Gate supports at most three independent inputs");
                remapped.put(edge.id(),new AntlineEdge(edge.id(),edge.from(),from ? port : edge.fromPort(),
                        edge.to(),to ? port : edge.toPort(),edge.channel(),edge.path(),edge.style(),edge.fromAutomatic(),edge.toAutomatic()));
            }
            for (AntlineEdge edge : remapped.values()) {
                if (edge.from().equals(node.id())) node.port(edge.fromPort());
                if (edge.to().equals(node.id())) node.port(edge.toPort());
            }
            edges.putAll(remapped);
        }
        for (AntlineEdge e : edges.values()) { if (e.from().equals(node.id())) node.port(e.fromPort()); if (e.to().equals(node.id())) node.port(e.toPort()); }
        nodes.put(node.id(), node); revision++;
    }
    /** Commit endpoint geometry and incident paths together, retaining all electrical identities. */
    public void relocate(Map<UUID,SurfacePoint> positions,Map<UUID,SurfacePath> paths) {
        for(var entry:positions.entrySet()) if(!nodes.containsKey(entry.getKey())) throw new IllegalArgumentException("Missing node");
        for(var edge:edges.values()) if(positions.containsKey(edge.from()) || positions.containsKey(edge.to())) {
            var path=paths.get(edge.id());
            if(path==null || !path.points().getFirst().equals(positions.getOrDefault(edge.from(),nodes.get(edge.from()).point()))
                    || !path.points().getLast().equals(positions.getOrDefault(edge.to(),nodes.get(edge.to()).point())))
                throw new IllegalArgumentException("Moved endpoint geometry");
        }
        positions.forEach((id,point) -> {
            var n=nodes.get(id);
            nodes.put(id,new AntlineNode(id,point,n.kind(),n.ports(),n.channel(),n.threshold(),n.inverted(),n.endpoint(),n.redstoneRole()));
        });
        paths.forEach((id,path) -> {
            var e=edges.get(id);
            edges.put(id,new AntlineEdge(id,e.from(),e.fromPort(),e.to(),e.toPort(),e.channel(),path,e.style(),e.fromAutomatic(),e.toAutomatic()));
        });
        if(!positions.isEmpty()) revision++;
    }
    public void replaceEdge(AntlineEdge edge) {
        if (!edges.containsKey(edge.id())) throw new IllegalArgumentException("Missing edge");
        edges.put(edge.id(), edge); revision++;
    }
    /** Editor assignments and kind changes commit together, or leave the graph untouched. */
    public void configureNode(AntlineNode node, Map<UUID,Integer> assignments) {
        AntlineGraph edited = load(save());
        edited.replaceNode(node);
        for (var assignment : assignments.entrySet()) {
            AntlineEdge edge = edited.edges.get(assignment.getKey());
            if (edge == null || !edge.from().equals(node.id()) && !edge.to().equals(node.id())) throw new IllegalArgumentException("Connection does not belong to this component");
            AntlineEdge next = new AntlineEdge(edge.id(),edge.from(),edge.from().equals(node.id()) ? assignment.getValue() : edge.fromPort(),
                    edge.to(),edge.to().equals(node.id()) ? assignment.getValue() : edge.toPort(),edge.channel(),edge.path(),edge.style(),!edge.from().equals(node.id()) && edge.fromAutomatic(),!edge.to().equals(node.id()) && edge.toAutomatic());
            net.mistersecret312.aperture_innovations.antline.AntlineConnections.validate(edited.nodes.get(next.from()),next.fromPort(),edited.nodes.get(next.to()),next.toPort());
            edited.replaceEdge(next);
        }
        nodes.clear(); nodes.putAll(edited.nodes); edges.clear(); edges.putAll(edited.edges); revision++;
    }
    public void removeEdge(UUID id) {
        if (edges.remove(id) == null) return;
        nodes.values().removeIf(n -> {
            if (edges.values().stream().anyMatch(e -> e.from().equals(n.id()) || e.to().equals(n.id()))) return false;
            if (n.endpoint() != null) pendingDisconnects.add(n.endpoint());
            return true;
        });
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
                    new SurfacePath(edge.path().points().subList(start,cut.getKey()+1)),edge.style(),start != 0 || edge.fromAutomatic(),true));
            from = node.id(); fromPort = 0; start = cut.getKey();
        }
        replacements.add(new AntlineEdge(UUID.randomUUID(),from,fromPort,edge.to(),edge.toPort(),edge.channel(),
                new SurfacePath(edge.path().points().subList(start,edge.path().points().size())),edge.style(),start != 0 || edge.fromAutomatic(),edge.toAutomatic()));
        junctions.forEach(n -> nodes.put(n.id(),n)); edges.remove(id); replacements.forEach(e -> edges.put(e.id(),e)); revision++;
    }
    public CompoundTag save() {
        CompoundTag t = new CompoundTag(); t.putInt("schema",SCHEMA); t.putUUID("id",id); t.putString("dimension",dimension.toString()); t.putLong("revision",revision);
        ListTag ns = new ListTag(), es = new ListTag(); nodes.values().forEach(n -> ns.add(n.save())); edges.values().forEach(e -> es.add(e.save()));
        t.put("nodes",ns); t.put("edges",es);
        if (!pendingDisconnects.isEmpty()) {
            ListTag pending = new ListTag(); pendingDisconnects.forEach(ref -> pending.add(ref.save()));
            t.put("pending_disconnects",pending);
        }
        return t;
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
        // Old named endpoints were explicit device connections. Infer their one-way vanilla role
        // from saved wiring; ordinary geometry and ambiguous bidirectional endpoints stay inert.
        for (Tag value : t.getList("nodes",Tag.TAG_COMPOUND)) {
            CompoundTag saved=(CompoundTag)value;
            AntlineNode node=g.nodes.get(saved.getUUID("id"));
            if (saved.contains("redstone_role") || node.endpoint()==null) continue;
            boolean source=false, sink=false;
            for (AntlineEdge edge:g.edges.values()) {
                if (edge.from().equals(node.id())) {
                    source |= node.port(edge.fromPort()).role()==AntlineNode.Role.OUTPUT;
                    sink |= node.port(edge.fromPort()).role()==AntlineNode.Role.INPUT;
                }
                if (edge.to().equals(node.id())) {
                    source |= node.port(edge.toPort()).role()==AntlineNode.Role.OUTPUT;
                    sink |= node.port(edge.toPort()).role()==AntlineNode.Role.INPUT;
                }
            }
            if (source != sink) g.nodes.put(node.id(),node.withRedstoneRole(source
                    ? net.mistersecret312.aperture_innovations.antline.AntlineRedstoneRole.INPUT
                    : net.mistersecret312.aperture_innovations.antline.AntlineRedstoneRole.OUTPUT));
        }
        for (Tag value : t.getList("pending_disconnects",Tag.TAG_COMPOUND))
            g.pendingDisconnects.add(AntlineEndpointRef.load((CompoundTag)value));
        g.revision = t.getLong("revision"); return g;
    }
}
