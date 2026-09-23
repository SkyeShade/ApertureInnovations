package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;

/** Repairs only changed component end-caps; the saved interior route and electrical ports stay intact. */
public final class AntlineEndpointGeometry {
    private record Face(BlockPos support,Direction face) {
        static Face of(SurfacePoint point) { return new Face(point.support(),point.face()); }
    }
    public static boolean reconcile(ServerLevel level,AntlineGraph graph) {
        Map<UUID,SurfacePoint> positions=new LinkedHashMap<>();
        for(var node:graph.nodes().values()) {
            var ref=node.endpoint();
            if(ref==null || !level.hasChunkAt(ref.position())) continue;
            var endpoint=AntlineEndpointResolver.resolve(level,ref.position());
            if(endpoint==null) continue;
            var point=endpoint.antlineAnchor(ref.position(),ref.port(),node.point());
            if(point!=null && !point.equals(node.point())) positions.put(node.id(),point);
        }
        return relocate(graph,positions);
    }
    public static boolean relocate(AntlineGraph graph,Map<UUID,SurfacePoint> positions) {
        if(positions.isEmpty()) return false;
        Map<UUID,SurfacePath> paths=new LinkedHashMap<>();
        for(var edge:graph.edges().values()) {
            if(!positions.containsKey(edge.from()) && !positions.containsKey(edge.to())) continue;
            List<SurfacePoint> points=new ArrayList<>(edge.path().points());
            var from=positions.getOrDefault(edge.from(),points.getFirst());
            var to=positions.getOrDefault(edge.to(),points.getLast());
            points=replaceStart(points,from);
            Collections.reverse(points);
            points=replaceStart(points,to);
            Collections.reverse(points);
            if(points.size()==1) points.add(points.getFirst()); // Two ports can share one grid dot.
            paths.put(edge.id(),new SurfacePath(points));
        }
        graph.relocate(positions,paths);
        return true;
    }
    private static List<SurfacePoint> replaceStart(List<SurfacePoint> original,SurfacePoint anchor) {
        if(original.getFirst().equals(anchor)) return original;
        int join=Math.min(1,original.size()-1);
        while(join<original.size()-1 && !original.get(join).centered()) join++;
        Set<Face> faces=new HashSet<>();
        original.subList(0,join+1).forEach(p -> faces.add(Face.of(p))); faces.add(Face.of(anchor));
        // Saved geometry, not a world query: repair also works while the far endpoint is unloaded.
        if(anchor.equals(original.get(join))) return new ArrayList<>(original.subList(join,original.size()));
        var prefix=SurfacePathfinder.find(List.of(anchor,original.get(join)),p -> faces.contains(Face.of(p)),24000)
                .orElseThrow(() -> new IllegalArgumentException("Cannot reconnect moved surface port"));
        List<SurfacePoint> points=new ArrayList<>(prefix.points());
        points.addAll(original.subList(join+1,original.size()));
        return points;
    }
}
