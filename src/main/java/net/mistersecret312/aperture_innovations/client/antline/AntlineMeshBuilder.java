package net.mistersecret312.aperture_innovations.client.antline;

import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.*;
import net.mistersecret312.aperture_innovations.ApertureInnovations;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;

public final class AntlineMeshBuilder
{
    public static final double NORMAL_OFFSET = .002;
    private static final double RADIUS = .085;
    public enum Texture {
        RELAY, CONNECTION;

        public ResourceLocation location(boolean active, boolean generic) {
            String suffix = generic ? "generic" : active ? "active" : "inactive";
            return ResourceLocation.fromNamespaceAndPath(ApertureInnovations.MODID,
                    "textures/antline/antline_" + name().toLowerCase(Locale.ROOT) + "_" + suffix + ".png");
        }
    }
    public record Vertex(Vec3 position, float u, float v) {}
    public record Dot(SurfacePoint surface, Vec3 center, Vertex a, Vertex b, Vertex c, Vertex d, Texture texture) {}
    public record Batch(AABB bounds, List<Dot> dots) {}

    /** Visual incidence only: independent crossing lanes do not acquire electrical connections. */
    public static Set<Vec3> connectionPoints(Collection<SurfacePath> paths) {
        Map<Vec3,Set<Vec3>> directions = new HashMap<>();
        Map<Vec3,Set<net.minecraft.core.Direction>> faces = new HashMap<>();
        Set<Vec3> connections = new HashSet<>();
        Set<Vec3> wraps = new HashSet<>();
        for (SurfacePath path : paths) {
            List<SurfacePoint> points = path.points();
            for (int i = 1; i < points.size(); i++) {
                SurfacePoint from = points.get(i-1), to = points.get(i);
                Vec3 a = from.position(), b = to.position();
                faces.computeIfAbsent(a,k -> new HashSet<>()).add(from.face());
                faces.computeIfAbsent(b,k -> new HashSet<>()).add(to.face());
                if (from.face() != to.face()) { wraps.add(a); wraps.add(b); }
                if (a.equals(b)) {
                    continue;
                }
                directions.computeIfAbsent(a,k -> new HashSet<>()).add(b.subtract(a).normalize());
                directions.computeIfAbsent(b,k -> new HashSet<>()).add(a.subtract(b).normalize());
            }
            // Treat repeated boundary samples as one bend, including a waypoint that reverses direction.
            for (int first = 0; first < points.size();) {
                Vec3 point = points.get(first).position();
                int last = first;
                while (last+1 < points.size() && points.get(last+1).position().equals(point)) last++;
                if (first > 0 && last+1 < points.size()) {
                    Vec3 before = points.get(first-1).position().subtract(point).normalize();
                    Vec3 after = points.get(last+1).position().subtract(point).normalize();
                    boolean wrap = points.get(first).face() != points.get(last).face()
                            || points.get(first-1).face() != points.get(last+1).face();
                    if (!wrap && before.dot(after) > -.999999) connections.add(point);
                }
                first = last+1;
            }
        }
        directions.forEach((point,rays) -> {
            if (rays.size() > 2) connections.add(point);
            else if (rays.size() == 2 && faces.getOrDefault(point,Set.of()).size() == 1
                    && !wraps.contains(point)) {
                Iterator<Vec3> iterator = rays.iterator();
                if (iterator.next().dot(iterator.next()) > -.999999) connections.add(point);
            }
        });
        return Set.copyOf(connections);
    }


    public static List<Batch> build(SurfacePath path) {
        Map<Long,List<Dot>> chunks = new LinkedHashMap<>();
        List<SurfacePoint> points = path.points();
        Set<Vec3> connections = connectionPoints(List.of(path));
        // The search lattice provides a continuous quarter-block pitch, including across coplanar blocks.
        for (int i = 0; i < points.size(); i++) {
            SurfacePoint p = points.get(i);
            if (i>0 && p.equals(points.get(i-1))) continue;
            Vec3 normal = Vec3.atLowerCornerOf(p.face().getNormal());
            Vec3 center = p.position().add(normal.scale(NORMAL_OFFSET));
            Vec3 u = Vec3.atLowerCornerOf(p.uAxis().getNormal()), v = Vec3.atLowerCornerOf(p.vAxis().getNormal());
            boolean flipped = u.cross(v).dot(normal) < 0;
            double minU = Math.max(0,p.u()/16.0-RADIUS), maxU = Math.min(1,p.u()/16.0+RADIUS);
            double minV = Math.max(0,p.v()/16.0-RADIUS), maxV = Math.min(1,p.v()/16.0+RADIUS);
            // Both representations at a coplanar block border are needed: each contributes a cropped half.
            double left = flipped ? maxU : minU, right = flipped ? minU : maxU;
            Dot dot = new Dot(p,center,
                    vertex(p,left,minV,flipped),vertex(p,right,minV,flipped),
                    vertex(p,right,maxV,flipped),vertex(p,left,maxV,flipped),
                    connections.contains(p.position()) ? Texture.CONNECTION : Texture.RELAY);
            chunks.computeIfAbsent(ChunkPos.asLong(p.support().getX()>>4,p.support().getZ()>>4),k -> new ArrayList<>()).add(dot);
        }
        List<Batch> batches = new ArrayList<>();
        for (List<Dot> dots : chunks.values()) {
            AABB bounds = new AABB(dots.getFirst().center(),dots.getFirst().center());
            for (Dot d : dots) bounds = bounds.minmax(new AABB(d.center(),d.center()));
            batches.add(new Batch(bounds.inflate(.15),List.copyOf(dots)));
        }
        return List.copyOf(batches);
    }

    private static Vertex vertex(SurfacePoint p, double u, double v, boolean flipped) {
        double du = u-p.u()/16.0, dv = v-p.v()/16.0;
        // Boundary vertices meet on the exact crease. Interior vertices retain the anti-z-fighting offset.
        double offset = Math.min(NORMAL_OFFSET,Math.min(Math.min(u,1-u),Math.min(v,1-v)));
        Vec3 position = p.position().add(Vec3.atLowerCornerOf(p.uAxis().getNormal()).scale(du))
                .add(Vec3.atLowerCornerOf(p.vAxis().getNormal()).scale(dv))
                .add(Vec3.atLowerCornerOf(p.face().getNormal()).scale(offset));
        float textureU = (float)((RADIUS + (flipped ? -du : du))/(2*RADIUS));
        float textureV = (float)((RADIUS-dv)/(2*RADIUS));
        return new Vertex(position,textureU,textureV);
    }
}
