package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.client.antline.AntlineMeshBuilder;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AntlineGridTest {
    @Test void allFacesSnapAndRoundTripAtExactEighthOffsetsIncludingNegativeBlocks() {
        for (Direction face : Direction.values()) for (int u : List.of(2,6,10,14)) for (int v : List.of(2,6,10,14)) {
            var p=new SurfacePoint(new BlockPos(-17,5,31),face,u,v);
            assertEquals(p,SurfacePoint.at(p.support(),face,p.position()));
            assertEquals(p,SurfacePoint.load(p.save()));
            assertTrue(p.centered());
        }
    }
    @Test void everyBlockBoundaryIsExactlyBetweenDotsWithoutAccumulatedOffset() {
        for (Direction face : Direction.values()) for (int axis=0;axis<2;axis++) for (int sign : List.of(-1,1)) {
            var p=new SurfacePoint(new BlockPos(-17,5,31),face,axis==0 ? sign<0?2:14 : 6,axis==1 ? sign<0?2:14 : 6);
            Direction tangent=axis==0?p.uAxis():p.vAxis(); if(sign<0) tangent=tangent.getOpposite();
            BlockPos adjacent=p.support().relative(tangent);
            var next=SurfacePathfinder.steps(p).stream().map(SurfacePathfinder.Step::point)
                    .filter(q -> q.support().equals(adjacent) && q.face()==face).findFirst().orElseThrow();
            assertEquals(.25,p.position().distanceTo(next.position()),1e-12);
            Vec3 midpoint=p.position().add(next.position()).scale(.5);
            double coordinate=tangent.getAxis()==Direction.Axis.X?midpoint.x:tangent.getAxis()==Direction.Axis.Y?midpoint.y:midpoint.z;
            assertEquals(Math.rint(coordinate),coordinate,1e-12);
            assertTrue(SurfacePathfinder.steps(next).stream().anyMatch(s -> s.point().equals(p)));
        }
    }
    @Test void everyConvexAndConcaveFaceTransitionIsReversibleAndHasNoJunctionMarker() {
        for (Direction face : Direction.values()) for (int u : List.of(2,14)) for (int v : List.of(2,14)) {
            var p=new SurfacePoint(BlockPos.ZERO,face,u,v);
            for (var step : SurfacePathfinder.steps(p)) {
                var q=step.point(); if(q.face()==face) continue;
                assertTrue(q.centered());
                assertEquals(.25,step.cost(),1e-12);
                assertTrue(SurfacePathfinder.steps(q).stream().anyMatch(s -> s.point().equals(p)),p+" -> "+q);
                var path=new SurfacePath(List.of(p,q));
                assertTrue(SurfacePathfinder.validate(path,s -> true));
                assertTrue(AntlineMeshBuilder.connectionPoints(List.of(path)).isEmpty());
                assertTrue(AntlineMeshBuilder.build(path).stream().flatMap(b -> b.dots().stream())
                        .allMatch(d -> d.texture()==AntlineMeshBuilder.Texture.RELAY));
            }
        }
    }
    @Test void newRoutesStayOnTheSameGridAcrossBlocksAndAroundCorners() {
        for (Direction face : Direction.values()) {
            var a=new SurfacePoint(BlockPos.ZERO,face,2,6);
            var b=new SurfacePoint(BlockPos.ZERO.relative(a.uAxis(),3),face,14,10);
            var path=SurfacePathfinder.find(List.of(a,b),p -> p.face()==face,24000).orElseThrow();
            assertTrue(path.points().stream().allMatch(SurfacePoint::centered));
            assertTrue(SurfacePathfinder.validate(path,p -> true));
            assertEquals(path,SurfacePathfinder.find(List.of(a,b),p -> p.face()==face,24000).orElseThrow());
        }
    }
    @Test void oldAndNewAnchorsCanConnectWithoutRewritingSavedGeometry() {
        var old=new SurfacePoint(BlockPos.ZERO,Direction.UP,8,8);
        var modern=new SurfacePoint(new BlockPos(1,0,0),Direction.UP,6,6);
        for (var targets : List.of(List.of(old,modern),List.of(modern,old))) {
            var path=SurfacePathfinder.find(targets,p -> p.face()==Direction.UP,24000).orElseThrow();
            assertEquals(targets.getFirst(),path.points().getFirst()); assertEquals(targets.getLast(),path.points().getLast());
            assertTrue(SurfacePathfinder.validate(path,p -> true));
            assertEquals(path,SurfacePath.load(path.save()));
        }
    }
    @Test void aRealBranchStillHasAMarkerAtAFaceWrap() {
        var center=new SurfacePoint(BlockPos.ZERO,Direction.UP,14,6);
        var wrap=SurfacePathfinder.steps(center).stream().map(SurfacePathfinder.Step::point).filter(p -> p.face()==Direction.EAST).findFirst().orElseThrow();
        var run=new SurfacePath(List.of(new SurfacePoint(BlockPos.ZERO,Direction.UP,10,6),center,wrap));
        var branch=new SurfacePath(List.of(center,new SurfacePoint(BlockPos.ZERO,Direction.UP,14,10)));
        assertFalse(AntlineMeshBuilder.connectionPoints(List.of(run)).contains(center.position()));
        assertTrue(AntlineMeshBuilder.connectionPoints(List.of(run,branch)).contains(center.position()));
    }
}
