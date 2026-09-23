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
        var view = new AntlineWorldAccess(level);
        BlockPos support = p.support(), outside = support.relative(p.face());
        if (!level.hasChunkAt(support) || !level.hasChunkAt(outside) || !level.getWorldBorder().isWithinBounds(support)) return false;
        var state = view.getBlockState(support);
        var endpoint = AntlineEndpointResolver.resolve(level,support);
        if (state.getBlock() instanceof DummyBlock && endpoint == null) return false;
        boolean device = endpoint != null || state.isSignalSource();
        if (!device && !state.isFaceSturdy(view, support, p.face())) return false;
        var outsideState = view.getBlockState(outside);
        var outsideEndpoint = AntlineEndpointResolver.resolve(level,outside);
        if (outsideState.getBlock() instanceof DummyBlock && outsideEndpoint == null) return false;
        if (outsideEndpoint instanceof net.minecraft.world.level.block.entity.BlockEntity) return true;
        var shape = outsideState.getCollisionShape(view,outside);
        return shape.isEmpty()
                || outsideEndpoint != null && !Block.isShapeFullBlock(shape);
    }

    public static List<Step> steps(SurfacePoint p) {
        if (p.centered()) return centeredSteps(p);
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
                out.add(new Step(SurfacePoint.legacyAt(p.support().relative(tangent),p.face(),pos),tangent,.02));
                out.add(new Step(SurfacePoint.legacyAt(p.support(),tangent,pos),p.face().getOpposite(),.06));
                out.add(new Step(SurfacePoint.legacyAt(p.support().relative(p.face()).relative(tangent),tangent.getOpposite(),pos),p.face(),.06));
            }
        }
        return out;
    }

    private static List<Step> centeredSteps(SurfacePoint p) {
        List<Step> out = new ArrayList<>(8);
        for (int axis = 0; axis < 2; axis++) for (int sign : new int[]{-1,1}) {
            int u = p.u() + (axis == 0 ? sign*4 : 0), v = p.v() + (axis == 1 ? sign*4 : 0);
            Direction tangent = axis == 0 ? p.uAxis() : p.vAxis();
            if (sign < 0) tangent = tangent.getOpposite();
            if (u >= 2 && u <= 14 && v >= 2 && v <= 14) {
                out.add(new Step(new SurfacePoint(p.support(),p.face(),u,v),tangent,.25));
            } else {
                Vec3 along = Vec3.atLowerCornerOf(tangent.getNormal());
                Vec3 normal = Vec3.atLowerCornerOf(p.face().getNormal());
                Vec3 crease = p.position().add(along.scale(.125));
                out.add(new Step(SurfacePoint.at(p.support().relative(tangent),p.face(),p.position().add(along.scale(.25))),tangent,.25));
                out.add(new Step(SurfacePoint.at(p.support(),tangent,crease.subtract(normal.scale(.125))),p.face().getOpposite(),.25));
                out.add(new Step(SurfacePoint.at(p.support().relative(p.face()).relative(tangent),tangent.getOpposite(),crease.add(normal.scale(.125))),p.face(),.25));
            }
        }
        return out;
    }

    /** Local adapter at an old saved anchor. Legacy paths keep their original geometry. */
    private static boolean gridAdapter(SurfacePoint a, SurfacePoint b) {
        if (!a.support().equals(b.support()) || a.face() != b.face() || a.centered() == b.centered()) return false;
        SurfacePoint old = a.legacy() ? a : b, modern = a.centered() ? a : b;
        return old.legacy() && modern.centered() && SurfacePoint.at(old.support(),old.face(),old.position()).equals(modern);
    }

    public static Optional<SurfacePath> find(Level level, List<SurfacePoint> targets) {
        return find(targets, p -> available(level,p), MAX_EXPANDED);
    }

    public static Optional<SurfacePath> find(List<SurfacePoint> targets, Predicate<SurfacePoint> available, int expansionLimit) {
        if (targets.size() < 2 || targets.size() > MAX_WAYPOINTS + 2 || targets.stream().anyMatch(p -> !p.centered() && !p.legacy() || !available.test(p))) return Optional.empty();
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
            List<Step> nextSteps = new ArrayList<>(steps(current.point()));
            SurfacePoint target = targets.get(Math.min(current.waypoint(),targets.size()-1));
            if (current.point().legacy() && target.centered())
                nextSteps.add(new Step(SurfacePoint.at(current.point().support(),current.point().face(),current.point().position()),current.incoming(),.18));
            if (gridAdapter(current.point(),target)) nextSteps.add(new Step(target,current.incoming(),.18));
            for (Step step : nextSteps) {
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
            if (steps(previous).stream().noneMatch(s -> s.point().equals(next)) && !gridAdapter(previous,next)) return false;
            length += previous.position().distanceTo(next.position());
        }
        return length <= MAX_LENGTH;
    }
}
