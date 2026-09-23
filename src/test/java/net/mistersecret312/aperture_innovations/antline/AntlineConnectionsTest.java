package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AntlineConnectionsTest {
    @Test void automaticStartRoleAdaptsToAButtonWithoutOverridingManualRoles() {
        var graph=graph(); var timer=node(0,AntlineNode.Kind.ENDPOINT); var button=node(1,AntlineNode.Kind.ENDPOINT);
        int output=AntlineConnections.select(graph,button,-1,AntlineNode.Role.INPUT,p -> p.role()==AntlineNode.Role.OUTPUT);
        assertEquals(button.outputPort(),output);
        assertEquals(timer.inputPort(),AntlineConnections.matchStart(graph,timer,timer.outputPort(),true,button,output,p -> true));
        assertThrows(IllegalArgumentException.class,() -> AntlineConnections.matchStart(graph,timer,timer.outputPort(),false,button,output,p -> true));
        assertThrows(IllegalArgumentException.class,() -> AntlineConnections.matchStart(graph,timer,timer.outputPort(),true,button,output,p -> p.role()==AntlineNode.Role.OUTPUT));
    }
    @Test void editorAssignmentsCommitAtomicallyAndPreserveXorTruthTableAfterReload() {
        var graph=graph(); var a=node(0,AntlineNode.Kind.ENDPOINT); var b=node(1,AntlineNode.Kind.ENDPOINT);
        var xor=node(2,AntlineNode.Kind.XOR); var sink=node(3,AntlineNode.Kind.ENDPOINT);
        var first=wire(graph,a,3,xor,0); var second=wire(graph,b,3,xor,1); var output=wire(graph,xor,3,sink,0);
        graph.configureNode(xor,Map.of(first.id(),1,second.id(),0));
        var copy=AntlineGraph.load(graph.save());
        assertFalse(copy.edges().get(first.id()).toAutomatic()); assertTrue(copy.edges().get(first.id()).fromAutomatic());
        assertTrue(copy.edges().get(output.id()).fromAutomatic());
        assertEquals(1,copy.edges().get(first.id()).toPort()); assertEquals(0,copy.edges().get(second.id()).toPort());
        for(int av:List.of(0,15)) for(int bv:List.of(0,15)) {
            var result=new AntlineSignalEngine(copy,Set.of()).settle(Map.of(new AntlineSignalEngine.Address(a.id(),3),av,new AntlineSignalEngine.Address(b.id(),3),bv));
            assertEquals((av>0)^(bv>0) ? 15 : 0,result.edges().get(output.id()));
        }
        var saved=copy.save();
        assertThrows(IllegalArgumentException.class,() -> copy.configureNode(xor,Map.of(first.id(),3)));
        assertEquals(saved,copy.save());
    }
    @Test void legacyExplicitEndpointsMigrateButOrdinaryGeometryDoesNot() {
        var g=graph(); var a=node(0,AntlineNode.Kind.ENDPOINT); var b=node(1,AntlineNode.Kind.ENDPOINT);
        var ar=new AntlineEndpointRef(g.dimension(),a.point().support(),Direction.UP,"signal");
        var br=new AntlineEndpointRef(g.dimension(),b.point().support(),Direction.UP,"signal");
        a=new AntlineNode(a.id(),a.point(),a.kind(),a.ports(),CHANNEL,1,false,ar);
        b=new AntlineNode(b.id(),b.point(),b.kind(),b.ports(),CHANNEL,1,false,br);
        wire(g,a,3,b,0);
        var ordinary=node(2,AntlineNode.Kind.JUNCTION); wire(g,a,3,ordinary,0);
        var old=g.save();
        for(var tag:old.getList("nodes",net.minecraft.nbt.Tag.TAG_COMPOUND)) ((net.minecraft.nbt.CompoundTag)tag).remove("redstone_role");
        var restored=AntlineGraph.load(old);
        assertEquals(AntlineRedstoneRole.INPUT,restored.nodes().get(a.id()).redstoneRole());
        assertEquals(AntlineRedstoneRole.OUTPUT,restored.nodes().get(b.id()).redstoneRole());
        assertEquals(AntlineRedstoneRole.NONE,restored.nodes().get(ordinary.id()).redstoneRole());
        assertEquals(restored.save(),AntlineGraph.load(restored.save()).save());
    }
    private static final String CHANNEL = "aperture_innovations:default";
    private AntlineGraph graph() { return new AntlineGraph(UUID.randomUUID(),ResourceLocation.parse("minecraft:overworld")); }
    private AntlineNode node(int x, AntlineNode.Kind kind) {
        return new AntlineNode(UUID.randomUUID(),new SurfacePoint(new BlockPos(x,0,0),Direction.UP,6,6),
                kind,AntlineNode.ports(kind),CHANNEL,1,false,null);
    }
    private int auto(AntlineGraph g, AntlineNode n, AntlineNode.Role role) {
        return AntlineConnections.select(g,n,-1,role,p -> true);
    }
    private AntlineEdge wire(AntlineGraph g, AntlineNode a, int ap, AntlineNode b, int bp) {
        AntlineConnections.validate(a,ap,b,bp);
        var edge = new AntlineEdge(UUID.randomUUID(),a.id(),ap,b.id(),bp,CHANNEL,new SurfacePath(List.of(a.point(),b.point())),AntlineStyle.DEFAULT);
        g.connect(a,b,edge); return edge;
    }
    @Test void autoConnectUsesSeparateXorInputsAndSurvivesDisconnectReconnectAndReload() {
        AntlineGraph g=graph();
        var a=node(0,AntlineNode.Kind.ENDPOINT); var b=node(1,AntlineNode.Kind.ENDPOINT);
        var xor=node(2,AntlineNode.Kind.XOR); var sink=node(3,AntlineNode.Kind.ENDPOINT);
        var first=wire(g,a,auto(g,a,AntlineNode.Role.OUTPUT),xor,auto(g,xor,AntlineNode.Role.INPUT));
        var second=wire(g,b,auto(g,b,AntlineNode.Role.OUTPUT),xor,auto(g,xor,AntlineNode.Role.INPUT));
        var output=wire(g,xor,auto(g,xor,AntlineNode.Role.OUTPUT),sink,auto(g,sink,AntlineNode.Role.INPUT));
        assertEquals(0,first.toPort()); assertEquals(1,second.toPort());
        for (AntlineGraph copy : List.of(g,AntlineGraph.load(g.save()))) {
            for (int av : List.of(0,15)) for (int bv : List.of(0,15)) {
                var result=new AntlineSignalEngine(copy,Set.of()).settle(Map.of(
                        new AntlineSignalEngine.Address(a.id(),3),av,new AntlineSignalEngine.Address(b.id(),3),bv));
                assertEquals(av ^ bv,result.edges().get(output.id()));
            }
        }
        g.removeEdge(first.id());
        assertEquals(0,auto(g,xor,AntlineNode.Role.INPUT));
        wire(g,a,3,xor,auto(g,xor,AntlineNode.Role.INPUT));
        assertEquals(g.save(),AntlineGraph.load(g.save()).save());
    }
    @Test void capabilitiesAllowSinkFirstAndRejectUnsupportedOrInvalidPorts() {
        var g=graph(); var sink=node(0,AntlineNode.Kind.ENDPOINT); var source=node(1,AntlineNode.Kind.ENDPOINT);
        assertEquals(0,AntlineConnections.select(g,sink,-1,AntlineNode.Role.OUTPUT,p -> p.role()==AntlineNode.Role.INPUT));
        assertThrows(IllegalArgumentException.class,() -> AntlineConnections.select(g,sink,3,AntlineNode.Role.OUTPUT,p -> p.role()==AntlineNode.Role.INPUT));
        assertThrows(IllegalArgumentException.class,() -> AntlineConnections.validate(source,3,sink,3));
        assertThrows(IllegalArgumentException.class,() -> AntlineConnections.validate(source,0,sink,0));
        assertThrows(IllegalArgumentException.class,() -> AntlineConnections.select(g,sink,2,AntlineNode.Role.INPUT,p -> true));
        assertDoesNotThrow(() -> wire(g,sink,0,source,3));
    }
    @Test void automaticGateInputsDoNotSilentlyShareWhenFullButExplicitSharingWorks() {
        var g=graph(); var gate=node(4,AntlineNode.Kind.AND);
        for (int i=0;i<3;i++) wire(g,node(i,AntlineNode.Kind.ENDPOINT),3,gate,auto(g,gate,AntlineNode.Role.INPUT));
        assertThrows(IllegalArgumentException.class,() -> auto(g,gate,AntlineNode.Role.INPUT));
        assertEquals(1,AntlineConnections.select(g,gate,1,AntlineNode.Role.INPUT,p -> true));
    }
    @Test void endpointAddressesKeepNamedPortsAndFacesAcrossReload() {
        var ref=new AntlineEndpointRef(ResourceLocation.parse("minecraft:overworld"),new BlockPos(-17,20,31),Direction.WEST,"input_b");
        assertEquals(ref,AntlineEndpointRef.load(ref.save()));
        assertTrue(new IAntlineConnectable.Port("input_b",false,true,Direction.WEST).acceptsFace(Direction.WEST));
        assertFalse(new IAntlineConnectable.Port("input_b",false,true,Direction.WEST).acceptsFace(Direction.EAST));
    }
    @Test void convertingAnExistingJunctionToXorRemapsItsInputAndOutputWires() {
        var g=graph(); var a=node(0,AntlineNode.Kind.ENDPOINT); var b=node(1,AntlineNode.Kind.ENDPOINT);
        var junction=node(2,AntlineNode.Kind.JUNCTION); var sink=node(3,AntlineNode.Kind.ENDPOINT);
        var first=wire(g,a,3,junction,0); var second=wire(g,b,3,junction,0); var output=wire(g,junction,0,sink,0);
        var gate=new AntlineNode(junction.id(),junction.point(),AntlineNode.Kind.XOR,AntlineNode.ports(AntlineNode.Kind.XOR),CHANNEL,1,false,null);
        g.replaceNode(gate);
        assertEquals(0,g.edges().get(first.id()).toPort()); assertEquals(1,g.edges().get(second.id()).toPort());
        assertEquals(3,g.edges().get(output.id()).fromPort());
        assertEquals(0,new AntlineSignalEngine(g,Set.of()).settle(Map.of(new AntlineSignalEngine.Address(a.id(),3),15,
                new AntlineSignalEngine.Address(b.id(),3),15)).edges().get(output.id()));
        assertEquals(g.save(),AntlineGraph.load(g.save()).save());
    }
    @Test void convertingTooManyIndependentInputsRejectsTheEntireEdit() {
        var g=graph(); var junction=node(8,AntlineNode.Kind.JUNCTION);
        for(int i=0;i<4;i++) wire(g,node(i,AntlineNode.Kind.ENDPOINT),3,junction,0);
        var before=g.save();
        var gate=new AntlineNode(junction.id(),junction.point(),AntlineNode.Kind.XOR,AntlineNode.ports(AntlineNode.Kind.XOR),CHANNEL,1,false,null);
        assertThrows(IllegalArgumentException.class,() -> g.replaceNode(gate));
        assertEquals(before,g.save());
    }
    @Test void disconnectedEndpointCleanupPersistsUntilReloadedAndReconnectCancelsIt() {
        var g=graph(); var a=node(0,AntlineNode.Kind.ENDPOINT); var sink=node(1,AntlineNode.Kind.ENDPOINT);
        var ref=new AntlineEndpointRef(g.dimension(),sink.point().support(),Direction.UP,"signal");
        var b=new AntlineNode(sink.id(),sink.point(),sink.kind(),sink.ports(),CHANNEL,1,false,ref);
        var edge=wire(g,a,3,b,0);
        g.removeEdge(edge.id());
        var restored=AntlineGraph.load(g.save());
        assertTrue(restored.pendingDisconnects().contains(ref));
        restored.connect(a,b,edge);
        assertTrue(restored.pendingDisconnects().isEmpty());
        restored.removeEdge(edge.id()); restored.acknowledgeDisconnect(ref);
        assertTrue(AntlineGraph.load(restored.save()).pendingDisconnects().isEmpty());
    }
    @Test void devicePortRolesAreNotHardcodedToZeroAndThree() {
        var g=graph(); var original=node(0,AntlineNode.Kind.ENDPOINT); var sink=node(1,AntlineNode.Kind.JUNCTION);
        var ports=List.of(new AntlineNode.Port(2,2,AntlineNode.Role.INPUT),new AntlineNode.Port(1,1,AntlineNode.Role.OUTPUT));
        var device=new AntlineNode(original.id(),original.point(),original.kind(),ports,CHANNEL,1,false,null);
        assertEquals(1,auto(g,device,AntlineNode.Role.OUTPUT)); assertEquals(2,auto(g,device,AntlineNode.Role.INPUT));
        var edge=wire(g,device,1,sink,0);
        assertEquals(15,new AntlineSignalEngine(g,Set.of()).settle(Map.of(new AntlineSignalEngine.Address(device.id(),1),15)).edges().get(edge.id()));
        assertEquals(ports,new AntlineGraphConfiguration(device,null).node().ports());
    }
    @Test void separateGraphAnchorsCannotHideFeedbackThroughTheSameDevice() {
        var g=graph(); var original=node(0,AntlineNode.Kind.ENDPOINT);
        var firstRef=new AntlineEndpointRef(g.dimension(),BlockPos.ZERO,Direction.UP,"signal");
        var secondRef=new AntlineEndpointRef(g.dimension(),BlockPos.ZERO,Direction.NORTH,"signal");
        var a=new AntlineNode(original.id(),original.point(),original.kind(),original.ports(),CHANNEL,1,false,firstRef);
        var b=new AntlineNode(UUID.randomUUID(),new SurfacePoint(BlockPos.ZERO,Direction.UP,10,6),a.kind(),a.ports(),CHANNEL,1,false,secondRef);
        var edge=wire(g,a,3,b,0);
        var result=new AntlineSignalEngine(g,Set.of()).settle(Map.of(new AntlineSignalEngine.Address(a.id(),3),15));
        assertTrue(result.faults().contains(edge.id()));
        assertEquals(0,result.edges().get(edge.id()));
    }
}
