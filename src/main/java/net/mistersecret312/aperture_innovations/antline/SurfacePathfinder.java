package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.blocks.multiblock.DummyBlock;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;

public final class SurfacePathfinder
{
    public static final int MAX_WAYPOINTS = 8, MAX_EXPANDED = 24000, MAX_LENGTH = 64;
    private record State(SurfacePoint point, Direction incoming, int waypoint) {}
    private record Entry(State state, double cost, double estimate, long order) {}
    public record Step(SurfacePoint point, Direction tangent, double cost) {}

    public static boolean available(Level level, SurfacePoint p) {
        BlockPos support = p.support(), outside = support.relative(p.face());
        if (!level.hasChunkAt(support) || !level.hasChunkAt(outside) || !level.getWorldBorder().isWithinBounds(support)) return false;
        var state = level.getBlockState(support);
        var endpoint = AntlineEndpointResolver.resolve(level,support);
        if (state.getBlock() instanceof DummyBlock && endpoint == null) return false;
        boolean device = endpoint != null || state.isSignalSource();
        if (!device && !state.isFaceSturdy(level, support, p.face())) return false;
        var outsideState = level.getBlockState(outside);
        var outsideEndpoint = AntlineEndpointResolver.resolve(level,outside);
        if (outsideState.getBlock() instanceof DummyBlock && outsideEndpoint == null) return false;
        var shape = outsideState.getCollisionShape(level,outside);
        return shape.isEmpty() || outsideEndpoint != null
                || outsideState.isSignalSource() && !Block.isShapeFullBlock(shape);
    }

    public static List<Step> steps(SurfacePoint p) {
        List<Step> out = new ArrayList<>(8);
        for (int axis = 0; axis < 2; axis++) for (int sign : new int[]{-1,1}) {
            int u = p.u() + (axis == 0 ? sign * 4 : 0), v = p.v() + (axis == 1 ? sign * 4 : 0);
            Direction tangent = axis == 0 ? p.uAxis() : p.vAxis();
            if (sign < 0) tangent = tangent.getOpposite();
            if (u >= 0 && u <= 16 && v >= 0 && v <= 16) {
                // A boundary may be crossed, but movement tangent to that boundary is not a surface run.
                if (axis == 0 && (p.v() == 0 || p.v() == 16)
                        || axis == 1 && (p.u() == 0 || p.u() == 16)) continue;
                out.add(new Step(new SurfacePoint(p.support(),p.face(),u,v),tangent,.25));
            } else {
                Vec3 pos = p.position();
                // All three transitions meet at the same integer boundary. The occupancy predicate selects legal ones.
                out.add(new Step(SurfacePoint.at(p.support().relative(tangent),p.face(),pos),tangent,.02));
                out.add(new Step(SurfacePoint.at(p.support(),tangent,pos),p.face().getOpposite(),.06));
                out.add(new Step(SurfacePoint.at(p.support().relative(p.face()).relative(tangent),tangent.getOpposite(),pos),p.face(),.06));
            }
        }
        return out;
    }

    public static Optional<SurfacePath> find(Level level, List<SurfacePoint> targets) {
        return find(targets, p -> available(level,p), MAX_EXPANDED);
    }

    public static Optional<SurfacePath> find(List<SurfacePoint> targets, Predicate<SurfacePoint> available, int expansionLimit) {
        if (targets.size() < 2 || targets.size() > MAX_WAYPOINTS + 2 || targets.stream().anyMatch(p -> p.u()%4 != 0 || p.v()%4 != 0 || !available.test(p))) return Optional.empty();
        SurfacePoint origin = targets.getFirst();
        if (targets.stream().anyMatch(p -> p.position().distanceTo(origin.position()) > MAX_LENGTH)) return Optional.empty();
        PriorityQueue<Entry> queue = new PriorityQueue<>(Comparator.comparingDouble(Entry::estimate).thenComparingLong(Entry::order));
        Map<State,Double> costs = new HashMap<>(); Map<State,State> parents = new HashMap<>();
        Map<SurfacePoint,Boolean> validity = new HashMap<>();
        State start = new State(origin,null,1); long order = 0;
        costs.put(start,0.0); queue.add(new Entry(start,0,heuristic(start,targets),order++));
        for (int expanded = 0; !queue.isEmpty() && expanded < expansionLimit; expanded++) {
            Entry entry = queue.remove(); State current = entry.state();
            if (entry.cost() > costs.getOrDefault(current,Double.POSITIVE_INFINITY)) continue;
            if (current.waypoint() == targets.size()) {
                List<SurfacePoint> path = new ArrayList<>();
                for (State cursor = current; cursor != null; cursor = parents.get(cursor)) {
                    if (path.isEmpty() || !path.getLast().equals(cursor.point())) path.add(cursor.point());
                }
                Collections.reverse(path);
                return path.size() >= 2 && path.size() <= SurfacePath.MAX_POINTS ? Optional.of(new SurfacePath(path)) : Optional.empty();
            }
            for (Step step : steps(current.point())) {
                SurfacePoint p = step.point();
                if (p.position().distanceTo(origin.position()) > MAX_LENGTH || !validity.computeIfAbsent(p,available::test)) continue;
                int waypoint = current.waypoint();
                while (waypoint < targets.size() && p.equals(targets.get(waypoint))) waypoint++;
                State next = new State(p,step.tangent(),waypoint);
                double cost = entry.cost() + step.cost() + (current.incoming() != null && current.incoming() != step.tangent() ? .08 : 0);
                if (cost > MAX_LENGTH || cost >= costs.getOrDefault(next,Double.POSITIVE_INFINITY)) continue;
                costs.put(next,cost); parents.put(next,current);
                queue.add(new Entry(next,cost,cost + heuristic(next,targets),order++));
            }
        }
        return Optional.empty();
    }
    private static double heuristic(State state, List<SurfacePoint> targets) {
        if (state.waypoint() >= targets.size()) return 0;
        double length = state.point().position().distanceTo(targets.get(state.waypoint()).position());
        for (int i = state.waypoint(); i + 1 < targets.size(); i++) length += targets.get(i).position().distanceTo(targets.get(i+1).position());
        return length;
    }
    public static boolean validate(Level level, SurfacePath path) {
        return validate(path, p -> available(level,p));
    }
    public static boolean validate(SurfacePath path, Predicate<SurfacePoint> available) {
        List<SurfacePoint> points = path.points(); double length = 0;
        for (int i = 0; i < points.size(); i++) {
            if (!available.test(points.get(i))) return false;
            if (i == 0) continue;
            SurfacePoint previous = points.get(i-1), next = points.get(i);
            if (steps(previous).stream().noneMatch(s -> s.point().equals(next))) return false;
            length += previous.position().distanceTo(next.position());
        }
        return length <= MAX_LENGTH;
    }
}
