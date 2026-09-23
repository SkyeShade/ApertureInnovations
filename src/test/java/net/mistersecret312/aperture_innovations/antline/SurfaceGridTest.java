package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceGridTest {
    private static final BlockPos SUPPORT=new BlockPos(-7,12,31);

    @Test void allNinePlacementsUseFourOrdinaryDotsOnEveryFaceAndOrientation() {
        for(var face:Direction.values()) for(int column=0;column<3;column++) for(int row=0;row<3;row++) {
            var footprint=SurfaceGrid.square(SUPPORT,face,column,row,2);
            assertEquals(4,footprint.points().size());
            assertEquals(footprint,SurfaceGrid.nearest(SUPPORT,face,footprint.center().position(),2));
            for(var point:footprint.points()) {
                assertTrue(point.centered());
                assertEquals(point,SurfacePoint.at(SUPPORT,face,point.position()));
                assertTrue(footprint.bounds().inflate(.02).contains(point.position()));
            }
            Set<SurfacePoint> ports=new HashSet<>();
            for(var up:Direction.values()) if(up.getAxis()!=face.getAxis()) {
                for(var kind:AntlineSurfaceComponent.Kind.values()) {
                    var component=new AntlineSurfaceComponent("test",kind,footprint,up);
                    var restored=AntlineSurfaceComponent.load(component.save());
                    assertEquals(footprint,restored.footprint);
                    assertEquals(component.anchor(),restored.anchor());
                    assertEquals(component.bounds(),restored.bounds());
                    assertTrue(footprint.contains(component.anchor()));
                    assertNotEquals(footprint.center(),component.anchor());
                    assertNotEquals(new SurfacePoint(SUPPORT,face,8,8),component.anchor());
                    ports.add(component.anchor());
                }
            }
            assertEquals(new HashSet<>(footprint.points()),ports);
        }
    }
    @Test void invalidOriginsAreRejectedAndCursorSnappingClampsToFace() {
        for(int column:new int[]{-1,3,4}) assertThrows(IllegalArgumentException.class,() -> SurfaceGrid.square(SUPPORT,Direction.UP,column,0,2));
        for(int row:new int[]{-1,3,4}) assertThrows(IllegalArgumentException.class,() -> SurfaceGrid.square(SUPPORT,Direction.UP,0,row,2));
        assertEquals(0,SurfaceGrid.nearest(SUPPORT,Direction.UP,new SurfacePoint(SUPPORT,Direction.UP,0,0).position(),2).column());
        assertEquals(2,SurfaceGrid.nearest(SUPPORT,Direction.UP,new SurfacePoint(SUPPORT,Direction.UP,16,16).position(),2).column());
        assertEquals(1,SurfaceGrid.nearest(SUPPORT,Direction.UP,new SurfacePoint(SUPPORT,Direction.UP,8,8).position(),2).row());
    }
    @Test void occupiedCellsDetermineOverlapAndIndependentBounds() {
        for(var face:Direction.values()) for(int x=0;x<3;x++) for(int y=0;y<3;y++) {
            var first=SurfaceGrid.square(SUPPORT,face,x,y,2);
            for(int u=0;u<3;u++) for(int v=0;v<3;v++) {
                var second=SurfaceGrid.square(SUPPORT,face,u,v,2);
                boolean shared=first.points().stream().anyMatch(second::contains);
                assertEquals(shared,first.overlaps(second));
                assertEquals(shared,first.bounds().intersects(second.bounds()));
            }
        }
    }
    @Test void previousLargeAndCompactPlacementsKeepTheirVisualCenters() {
        for(var face:Direction.values()) for(int u:new int[]{4,8,12}) for(int v:new int[]{4,8,12}) {
            var center=new SurfacePoint(SUPPORT,face,u,v);
            var c=new AntlineSurfaceComponent("legacy",AntlineSurfaceComponent.Kind.TIMER,center,center.vAxis());
            var old=c.save(); old.remove("footprint"); old.putInt("footprint_version",1);
            old.put("anchor",new SurfacePoint(SUPPORT,face,8,8).save()); old.put("grid_anchor",center.save());
            var migrated=AntlineSurfaceComponent.load(old);
            assertEquals(center,migrated.center()); assertTrue(migrated.anchor().centered());
            assertEquals("legacy",migrated.port);
            old.remove("footprint_version"); old.remove("grid_anchor");
            var compact=new SurfacePoint(SUPPORT,face,6,10); old.put("anchor",compact.save());
            migrated=AntlineSurfaceComponent.load(old);
            assertEquals(compact,migrated.center()); assertEquals(compact,migrated.anchor());
        }
    }
    @Test void movingAndRotatingPortsRepairsGeometryWithoutChangingWireIdentity() {
        for(var face:Direction.values()) {
            var legacy=new SurfacePoint(SUPPORT,face,8,8);
            var end=new SurfacePoint(SUPPORT,face,14,14);
            var a=node(legacy); var b=node(end); var graph=new AntlineGraph(UUID.randomUUID(),net.minecraft.resources.ResourceLocation.parse("minecraft:overworld"));
            var path=SurfacePathfinder.find(List.of(legacy,end),p -> p.support().equals(SUPPORT)&&p.face()==face,24000).orElseThrow();
            var edge=new AntlineEdge(UUID.randomUUID(),a.id(),0,b.id(),0,a.channel(),path,AntlineStyle.DEFAULT);
            graph.connect(a,b,edge);
            for(var up:Direction.values()) if(up.getAxis()!=face.getAxis()) for(int x=0;x<3;x++) for(int y=0;y<3;y++) {
                var component=new AntlineSurfaceComponent("a",AntlineSurfaceComponent.Kind.TIMER,SurfaceGrid.square(SUPPORT,face,x,y,2),up);
                AntlineEndpointGeometry.relocate(graph,Map.of(a.id(),component.anchor()));
                assertEquals(component.anchor(),graph.nodes().get(a.id()).point());
                var repaired=graph.edges().get(edge.id());
                assertEquals(component.anchor(),repaired.path().points().getFirst());
                assertEquals(end,repaired.path().points().getLast());
                assertTrue(repaired.path().points().stream().allMatch(SurfacePoint::centered));
                assertEquals(edge.fromPort(),repaired.fromPort()); assertEquals(edge.style(),repaired.style());
                graph=AntlineGraph.load(graph.save());
            }
        }
    }
    private static AntlineNode node(SurfacePoint point) {
        return new AntlineNode(UUID.randomUUID(),point,AntlineNode.Kind.JUNCTION,AntlineNode.ports(AntlineNode.Kind.JUNCTION),"aperture_innovations:default",1,false,null);
    }
}
