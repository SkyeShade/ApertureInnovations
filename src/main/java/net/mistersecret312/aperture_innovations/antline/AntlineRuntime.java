package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.world.level.ChunkPos;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;

/** Rebuilt indices are not serialized. A graph owns structure; a runtime owns availability and signal. */
public final class AntlineRuntime
{
    public final AntlineGraph graph;
    public final Map<Long,Set<UUID>> chunks = new HashMap<>();
    public final Map<UUID,Integer> signals = new HashMap<>();
    public final Set<UUID> unavailable = new HashSet<>();
    public final Set<UUID> faults = new HashSet<>();
    private long indexedRevision = -1;
    public AntlineRuntime(AntlineGraph graph) { this.graph = graph; }
    public void index() {
        if (indexedRevision == graph.revision()) return;
        chunks.clear();
        for (AntlineEdge edge : graph.edges().values()) for (SurfacePoint p : edge.path().points())
            chunks.computeIfAbsent(ChunkPos.asLong(p.support().getX() >> 4,p.support().getZ() >> 4),k -> new HashSet<>()).add(edge.id());
        indexedRevision = graph.revision();
        signals.keySet().retainAll(graph.edges().keySet());
    }
}
