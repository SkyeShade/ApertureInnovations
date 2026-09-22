package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AntlineGraphTest
{
    private static final String CHANNEL = "aperture_innovations:default";
    private AntlineGraph graph() { return new AntlineGraph(UUID.randomUUID(),ResourceLocation.parse("minecraft:overworld")); }
    private SurfacePoint point(int x) { return new SurfacePoint(new BlockPos(x,0,0),Direction.UP,8,8); }
    private AntlineNode node(int x, AntlineNode.Kind kind) { return new AntlineNode(UUID.randomUUID(),point(x),kind,AntlineNode.ports(kind),CHANNEL,8,false,null); }
    private AntlineEdge wire(AntlineGraph g, AntlineNode a, int ap, AntlineNode b, int bp) {
        AntlineEdge e = new AntlineEdge(UUID.randomUUID(),a.id(),ap,b.id(),bp,CHANNEL,new SurfacePath(List.of(a.point(),b.point())),AntlineStyle.DEFAULT);
        g.connect(a,b,e); return e;
    }
    private AntlineSignalEngine.Address address(AntlineNode n, int p) { return new AntlineSignalEngine.Address(n.id(),p); }
    @Test void roundTripPreservesIdsPortsDimensionsAndExplicitWhite() {
        AntlineGraph g = graph(); AntlineNode a = node(0,AntlineNode.Kind.CROSSOVER), b = node(1,AntlineNode.Kind.JUNCTION);
        AntlineEdge e = wire(g,a,2,b,0);
        g.replaceEdge(new AntlineEdge(e.id(),e.from(),e.fromPort(),e.to(),e.toPort(),CHANNEL,e.path(),new AntlineStyle(-1,-1,128,false,true)));
        AntlineGraph copy = AntlineGraph.load(g.save());
        assertEquals(g.save(),copy.save()); assertEquals(g.id(),copy.id()); assertEquals(g.revision(),copy.revision());
        assertFalse(copy.edges().get(e.id()).style().defaultColors());
        assertNotEquals(g.id(),graph().id());
        CompoundTag otherDimension = g.save(); otherDimension.putString("dimension","minecraft:the_nether");
        assertNotEquals(copy.dimension(),AntlineGraph.load(otherDimension).dimension());
    }
    @Test void passiveLoopUsesMaximumAndClearsRemovedSourcesWithoutSegmentDelay() {
        AntlineGraph g = graph(); AntlineNode a=node(0,AntlineNode.Kind.JUNCTION), b=node(1,AntlineNode.Kind.JUNCTION), c=node(2,AntlineNode.Kind.JUNCTION);
        AntlineEdge ab=wire(g,a,0,b,0), bc=wire(g,b,1,c,0), ca=wire(g,c,1,a,1);
        AntlineSignalEngine engine = new AntlineSignalEngine(g,Set.of());
        assertEquals(Map.of(ab.id(),13,bc.id(),13,ca.id(),13),engine.settle(Map.of(address(a,0),3,address(c,0),13)).edges());
        assertEquals(3,engine.settle(Map.of(address(a,0),3)).edges().get(bc.id()));
        assertTrue(engine.settle(Map.of()).edges().values().stream().allMatch(v -> v==0));
    }
    @Test void bridgeKeepsLanesIsolatedEvenAtTheSamePosition() {
        AntlineGraph g=graph(); AntlineNode cross=node(0,AntlineNode.Kind.CROSSOVER), a=node(1,AntlineNode.Kind.JUNCTION), b=node(2,AntlineNode.Kind.JUNCTION), c=node(3,AntlineNode.Kind.JUNCTION), d=node(4,AntlineNode.Kind.JUNCTION);
        wire(g,a,0,cross,0); AntlineEdge laneA=wire(g,cross,2,b,0); wire(g,c,0,cross,1); AntlineEdge laneB=wire(g,cross,3,d,0);
        var result = new AntlineSignalEngine(g,Set.of()).settle(Map.of(address(a,0),15,address(c,0),4));
        assertEquals(15,result.edges().get(laneA.id())); assertEquals(4,result.edges().get(laneB.id()));
    }
    @Test void gateTruthTablesAndThreshold() {
        for (int a : List.of(0,15)) for (int b : List.of(0,15)) {
            List<Integer> inputs=List.of(a,b);
            assertEquals(a>0 && b>0 ? 15:0,AntlineSignalEngine.evaluate(AntlineNode.Kind.AND,inputs,8,false));
            assertEquals(Math.max(a,b),AntlineSignalEngine.evaluate(AntlineNode.Kind.OR,inputs,8,false));
            assertEquals((a>0) != (b>0) ? 15:0,AntlineSignalEngine.evaluate(AntlineNode.Kind.XOR,inputs,8,false));
        }
        assertEquals(0,AntlineSignalEngine.evaluate(AntlineNode.Kind.THRESHOLD,List.of(7),8,false));
        assertEquals(15,AntlineSignalEngine.evaluate(AntlineNode.Kind.THRESHOLD,List.of(8),8,false));
        assertEquals(11,AntlineSignalEngine.evaluate(AntlineNode.Kind.OR,List.of(4),8,true));
    }
    @Test void chainSettlesBeforePublishingAndPositiveFeedbackCanReset() {
        AntlineGraph g=graph(); AntlineNode a=node(0,AntlineNode.Kind.JUNCTION), or=node(1,AntlineNode.Kind.OR), and=node(2,AntlineNode.Kind.AND), out=node(3,AntlineNode.Kind.JUNCTION);
        wire(g,a,0,or,0); wire(g,or,3,and,0); wire(g,or,3,or,1); AntlineEdge result=wire(g,and,3,out,0);
        AntlineSignalEngine engine=new AntlineSignalEngine(g,Set.of());
        assertEquals(12,engine.settle(Map.of(address(a,0),12)).edges().get(result.id()));
        assertEquals(0,engine.settle(Map.of()).edges().get(result.id()));
    }
    @Test void inversionXorAndStatefulFeedbackFaultWithoutUnboundedEvaluation() {
        for (AntlineNode.Kind kind : List.of(AntlineNode.Kind.OR,AntlineNode.Kind.XOR,AntlineNode.Kind.ENDPOINT)) {
            AntlineGraph g=graph(); AntlineNode n=node(0,kind);
            if (kind==AntlineNode.Kind.OR) n=new AntlineNode(n.id(),n.point(),kind,n.ports(),CHANNEL,1,true,null);
            AntlineEdge e=wire(g,n,3,n,0);
            var result=new AntlineSignalEngine(g,Set.of()).settle(Map.of(address(n,3),15));
            assertTrue(result.faults().contains(e.id())); assertEquals(0,result.edges().get(e.id()));
        }
    }
    @Test void unavailableGeometryAndChannelMismatchDoNotConduct() {
        AntlineGraph g=graph(); AntlineNode a=node(0,AntlineNode.Kind.JUNCTION), b=node(1,AntlineNode.Kind.JUNCTION);
        AntlineEdge e=wire(g,a,0,b,0);
        assertEquals(0,new AntlineSignalEngine(g,Set.of(e.id())).settle(Map.of(address(a,0),15)).ports().get(address(b,0)));
        g.replaceEdge(new AntlineEdge(e.id(),e.from(),0,e.to(),0,"test:other",e.path(),e.style()));
        assertEquals(0,new AntlineSignalEngine(g,Set.of()).settle(Map.of(address(a,0),15)).ports().get(address(b,0)));
        assertEquals(1,g.edges().size());
    }
    @Test void brokenInputStillCountsAsAnUnpoweredAndGateInput() {
        AntlineGraph g=graph(); AntlineNode a=node(0,AntlineNode.Kind.JUNCTION), b=node(1,AntlineNode.Kind.JUNCTION), gate=node(2,AntlineNode.Kind.AND), sink=node(3,AntlineNode.Kind.JUNCTION);
        wire(g,a,0,gate,0); AntlineEdge broken=wire(g,b,0,gate,1), output=wire(g,gate,3,sink,0);
        var result=new AntlineSignalEngine(g,Set.of(broken.id())).settle(Map.of(address(a,0),15,address(b,0),15));
        assertEquals(0,result.edges().get(output.id()));
    }
    @Test void portsAreValidatedAndCancellingDraftDoesNotMutateGraph() {
        AntlineGraph g=graph(); AntlineNode a=node(0,AntlineNode.Kind.ENDPOINT), b=node(1,AntlineNode.Kind.JUNCTION);
        assertThrows(IllegalArgumentException.class,() -> wire(g,a,1,b,0));
        AntlinePlacementSession session = new AntlinePlacementSession(g.revision(),a,3,0);
        session.points.add(point(2)); session.undo(); session.destination=b; session.candidate=new SurfacePath(List.of(a.point(),b.point())); session.undo();
        assertNull(session.candidate); assertEquals(0,g.revision()); assertTrue(g.edges().isEmpty());
    }
    @Test void malformedConfigurationIsRejectedBeforeGraphMutation() {
        AntlineNode node=node(0,AntlineNode.Kind.JUNCTION);
        AntlineGraphConfiguration configuration=new AntlineGraphConfiguration(node,null);
        CompoundTag values=new CompoundTag(); values.putString("channel","invalid#channel");
        assertThrows(IllegalArgumentException.class,() -> configuration.apply(values,RegistryAccess.EMPTY));
        assertEquals(node,configuration.node());
    }
    @Test void splitCreatesAnExplicitJunctionAndPreservesStyle() {
        AntlineGraph g=graph(); AntlineNode a=node(0,AntlineNode.Kind.JUNCTION), b=node(2,AntlineNode.Kind.JUNCTION), middle=node(1,AntlineNode.Kind.JUNCTION);
        AntlineEdge e=new AntlineEdge(UUID.randomUUID(),a.id(),0,b.id(),0,CHANNEL,new SurfacePath(List.of(a.point(),middle.point(),b.point())),AntlineStyle.DEFAULT);
        g.connect(a,b,e); g.splitEdge(e.id(),List.of(middle));
        assertEquals(2,g.edges().size()); assertEquals(3,g.nodes().size()); assertTrue(g.edges().containsKey(e.id()));
        var result=new AntlineSignalEngine(g,Set.of()).settle(Map.of(address(middle,0),11));
        assertTrue(result.edges().values().stream().allMatch(v -> v==11));
        assertEquals(g.save(),AntlineGraph.load(g.save()).save());
    }
}
