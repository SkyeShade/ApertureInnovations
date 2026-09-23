package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.*;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SurfacePathfinderTest
{
    private SurfacePoint p(BlockPos block, Direction face, int u, int v) { return new SurfacePoint(block,face,u,v); }
    private SurfacePath route(List<SurfacePoint> targets, Predicate<SurfacePoint> available) {
        return SurfacePathfinder.find(targets,available,24000).orElseThrow();
    }
    private void continuous(SurfacePath path) {
        for (int i=1;i<path.points().size();i++) {
            SurfacePoint next=path.points().get(i);
            assertTrue(SurfacePathfinder.steps(path.points().get(i-1)).stream().anyMatch(s -> s.point().equals(next)));
        }
    }
    @Test void straightCoplanarTurnAdjacentBlockAndOrderedWaypoint() {
        SurfacePoint start=p(BlockPos.ZERO,Direction.UP,4,4), turn=p(BlockPos.ZERO,Direction.UP,12,12), end=p(new BlockPos(2,0,0),Direction.UP,8,12);
        Predicate<SurfacePoint> plane=q -> q.face()==Direction.UP && q.support().getY()==0 && Math.abs(q.support().getX())<4 && Math.abs(q.support().getZ())<4;
        SurfacePath path=route(List.of(start,turn,end),plane);
        continuous(path); assertEquals(start,path.points().getFirst()); assertEquals(end,path.points().getLast());
        assertTrue(path.points().indexOf(turn)>0); assertEquals(path,route(List.of(start,turn,end),plane));
    }
    @Test void outerCornerFromFloorToWall() {
        SurfacePoint start=p(BlockPos.ZERO,Direction.UP,8,8), end=p(BlockPos.ZERO,Direction.EAST,8,8);
        SurfacePath path=route(List.of(start,end),q -> q.support().equals(BlockPos.ZERO) && (q.face()==Direction.UP || q.face()==Direction.EAST));
        continuous(path); assertTrue(path.points().stream().anyMatch(q -> q.u()==16 || q.v()==16));
    }
    @Test void innerCornerFromFloorToWall() {
        BlockPos wall=new BlockPos(1,1,0);
        SurfacePoint start=p(BlockPos.ZERO,Direction.UP,8,8), end=p(wall,Direction.WEST,8,8);
        SurfacePath path=route(List.of(start,end),q -> q.support().equals(BlockPos.ZERO) && q.face()==Direction.UP || q.support().equals(wall) && q.face()==Direction.WEST);
        continuous(path); assertEquals(end,path.points().getLast());
    }
    @Test void ceilingAndAllFaceCoordinatesRoundTrip() {
        for (Direction face : Direction.values()) {
            SurfacePoint a=p(BlockPos.ZERO,face,4,8), b=p(BlockPos.ZERO,face,12,8);
            assertEquals(a,SurfacePoint.legacyAt(a.support(),face,a.position())); assertEquals(a,SurfacePoint.load(a.save()));
            continuous(route(List.of(a,b),q -> q.support().equals(BlockPos.ZERO) && q.face()==face));
        }
    }
    @Test void missingSurfaceAndBoundsTerminateWithoutRoute() {
        SurfacePoint start=p(BlockPos.ZERO,Direction.UP,4,4), end=p(new BlockPos(100,0,0),Direction.UP,4,4);
        assertTrue(SurfacePathfinder.find(List.of(start,end),q -> true,24000).isEmpty());
        assertTrue(SurfacePathfinder.find(List.of(start,p(BlockPos.ZERO,Direction.UP,12,12)),q -> false,24000).isEmpty());
        assertTrue(SurfacePathfinder.find(List.of(start,p(BlockPos.ZERO,Direction.UP,12,12)),q -> true,1).isEmpty());
        assertThrows(IllegalArgumentException.class,() -> p(BlockPos.ZERO,Direction.UP,17,8));
    }
    @Test void everyFaceRejectsRunsAlongAnyOfItsFourSeams() {
        for (Direction face : Direction.values()) for (int boundary : List.of(0,16)) {
            SurfacePoint a=p(BlockPos.ZERO,face,boundary,4), b=p(BlockPos.ZERO,face,boundary,8);
            assertFalse(SurfacePathfinder.validate(new SurfacePath(List.of(a,b)),q -> true));
            assertFalse(SurfacePathfinder.validate(new SurfacePath(List.of(b,a)),q -> true));
            a=p(BlockPos.ZERO,face,4,boundary); b=p(BlockPos.ZERO,face,8,boundary);
            assertFalse(SurfacePathfinder.validate(new SurfacePath(List.of(a,b)),q -> true));
            assertFalse(SurfacePathfinder.validate(new SurfacePath(List.of(b,a)),q -> true));
        }
    }
    @Test void seamEndpointsCanRouteThroughTheFaceInteriorButNotAlongTheSeam() {
        SurfacePoint start=p(BlockPos.ZERO,Direction.UP,0,4), end=p(BlockPos.ZERO,Direction.UP,0,12);
        Predicate<SurfacePoint> face=q -> q.support().equals(BlockPos.ZERO) && q.face()==Direction.UP;
        SurfacePath path=route(List.of(start,end),face);
        assertTrue(SurfacePathfinder.validate(path,face));
        assertTrue(path.points().stream().anyMatch(q -> q.u()>0));
        assertTrue(SurfacePathfinder.find(List.of(start,end),q -> face.test(q) && q.u()==0,24000).isEmpty());
    }
    @Test void perpendicularBorderCrossingAndWrappingStillValidate() {
        SurfacePoint a=p(BlockPos.ZERO,Direction.UP,12,8), border=p(BlockPos.ZERO,Direction.UP,16,8);
        SurfacePoint nextBorder=p(new BlockPos(1,0,0),Direction.UP,0,8), b=p(new BlockPos(1,0,0),Direction.UP,4,8);
        assertTrue(SurfacePathfinder.validate(new SurfacePath(List.of(a,border,nextBorder,b)),q -> true));
        SurfacePoint outer=p(BlockPos.ZERO,Direction.EAST,8,16), side=p(BlockPos.ZERO,Direction.EAST,8,12);
        assertTrue(SurfacePathfinder.validate(new SurfacePath(List.of(a,border,outer,side)),q -> true));
        SurfacePoint inner=p(new BlockPos(1,1,0),Direction.WEST,8,0), wall=p(new BlockPos(1,1,0),Direction.WEST,8,4);
        assertTrue(SurfacePathfinder.validate(new SurfacePath(List.of(a,border,inner,wall)),q -> true));
    }
    @Test void switchingFacesCannotBypassTheSeamRunRule() {
        SurfacePoint top=p(BlockPos.ZERO,Direction.UP,16,4), side=p(BlockPos.ZERO,Direction.EAST,4,16);
        SurfacePoint along=p(BlockPos.ZERO,Direction.EAST,8,16);
        assertFalse(SurfacePathfinder.validate(new SurfacePath(List.of(top,side,along)),q -> true));
    }
}
