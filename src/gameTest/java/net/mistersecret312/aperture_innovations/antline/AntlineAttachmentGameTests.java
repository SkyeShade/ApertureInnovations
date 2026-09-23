package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.*;
import net.mistersecret312.aperture_innovations.block_entities.*;
import net.mistersecret312.aperture_innovations.blocks.multiblock.OrientedMasterBlock;
import net.mistersecret312.aperture_innovations.data.AntlineData;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import net.mistersecret312.aperture_innovations.init.BlockInit;
import net.mistersecret312.aperture_innovations.items.AntlineSurfaceItem;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("aperture_innovations")
@PrefixGameTestTemplate(false)
public final class AntlineAttachmentGameTests {
    private static final String CHANNEL="aperture_innovations:default";
    @GameTest(template="antline_empty",timeoutTicks=90)
    public static void largeButtonAutomaticBothDirectionsNativePressAndReload(GameTestHelper h) { button(h,false); }
    @GameTest(template="antline_empty",timeoutTicks=90)
    public static void pedestalAutomaticBothDirectionsNativePressAndReload(GameTestHelper h) { button(h,true); }
    @GameTest(template="antline_empty",timeoutTicks=80)
    public static void buttonAttachmentsFollowAllMountingFacesAndOrientations(GameTestHelper h) {
        var level=h.getLevel();
        for(int type=0;type<2;type++) for(var normal:Direction.values()) for(int rotation=0;rotation<2;rotation++) {
            var pos=h.absolutePos(new BlockPos(3072+normal.ordinal()*8,120+rotation*8,3072+type*16));
            var block=(OrientedMasterBlock)(type==0?BlockInit.LARGE_BUTTON.get():BlockInit.PEDESTAL_BUTTON.get());
            var facing=normal.getAxis().isVertical() ? (rotation==0?Direction.NORTH:Direction.EAST) : (rotation==0?Direction.UP:Direction.DOWN);
            level.setBlockAndUpdate(pos,block.defaultBlockState().setValue(OrientedMasterBlock.NORMAL,normal).setValue(OrientedMasterBlock.FACING,facing));
            var source=(IAntlineButtonSource)level.getBlockEntity(pos);
            var points=source.antlineAttachments(pos,"signal");
            h.assertTrue(!points.isEmpty(),"Every supported mounting orientation has grid attachments");
            for(var point:points) level.setBlockAndUpdate(point.support(),Blocks.STONE.defaultBlockState());
            block.setPlacedBy(level,pos,level.getBlockState(pos),null,ItemStack.EMPTY);
            for(var point:points) {
                var ref=AntlineEndpointResolver.reference(level,point);
                h.assertTrue(ref!=null && ref.position().equals(pos),"Rotated base/dummy grid cells resolve source: "+type+" "+normal+" "+facing+" "+point);
                h.assertTrue(point.centered() && point.face()==normal,"Rotated attachment stays on authoritative mounting-face grid");
                h.assertTrue(source.antlinePoint(pos,normal,point.position()).equals(point),"Rotated button does not snap to block center");
            }
        }
        h.succeed();
    }
    private static IAntlineButtonSource place(ServerLevel level,BlockPos pos,boolean pedestal) {
        for(int x=-3;x<=12;x++) for(int z=-3;z<=3;z++) level.setBlockAndUpdate(pos.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        var block=(OrientedMasterBlock)(pedestal?BlockInit.PEDESTAL_BUTTON.get():BlockInit.LARGE_BUTTON.get());
        level.setBlockAndUpdate(pos,block.defaultBlockState());
        block.setPlacedBy(level,pos,level.getBlockState(pos),null,ItemStack.EMPTY);
        return (IAntlineButtonSource)level.getBlockEntity(pos);
    }
    private static AntlineNode endpoint(ServerLevel level,SurfacePoint point) {
        var ref=AntlineEndpointResolver.reference(level,point);
        if(ref==null) throw new GameTestAssertException("Missing automatic endpoint: "+point);
        return new AntlineNode(UUID.randomUUID(),point,AntlineNode.Kind.ENDPOINT,AntlineNode.ports(AntlineNode.Kind.ENDPOINT),CHANNEL,1,false,ref);
    }
    private static AntlineNode junction(SurfacePoint point) {
        return new AntlineNode(UUID.randomUUID(),point,AntlineNode.Kind.JUNCTION,AntlineNode.ports(AntlineNode.Kind.JUNCTION),CHANNEL,1,false,null);
    }
    private static AntlineEdge connect(ServerLevel level,AntlineNode from,AntlineNode to) {
        var graph=AntlineData.get(level).graph(level);
        int a=AntlineConnections.select(graph,from,-1,AntlineNode.Role.OUTPUT,p -> from.endpoint()==null || AntlineEndpointResolver.supports(level,from.endpoint(),p));
        int b=AntlineConnections.select(graph,to,-1,AntlineNode.Role.INPUT,p -> to.endpoint()==null || AntlineEndpointResolver.supports(level,to.endpoint(),p));
        a=AntlineConnections.matchStart(graph,from,a,true,to,b,p -> from.endpoint()==null || AntlineEndpointResolver.supports(level,from.endpoint(),p));
        var edge=new AntlineEdge(UUID.randomUUID(),from.id(),a,to.id(),b,CHANNEL,SurfacePathfinder.find(level,List.of(from.point(),to.point())).orElseThrow(),AntlineStyle.DEFAULT);
        graph.connect(from,to,edge); return edge;
    }
    private static Runnable press(GameTestHelper h,BlockPos pos,boolean pedestal) {
        var level=h.getLevel();
        if(pedestal) {
            level.getBlockState(pos).useWithoutItem(level,h.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE),
                    new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false));
            return () -> {};
        }
        var block=(OrientedMasterBlock)level.getBlockState(pos).getBlock();
        var center=block.getFullShape(level,pos,level.getBlockState(pos)).bounds().move(pos).getCenter();
        var pig=EntityType.PIG.create(level); pig.setNoAi(true); pig.setNoGravity(true); pig.setPos(center.x,pos.getY()+.19,center.z);
        h.assertTrue(level.addFreshEntity(pig),"Pressure entity must spawn");
        h.assertTrue(level.getEntities((net.minecraft.world.entity.Entity)null,pig.getBoundingBox()).contains(pig),"Pressure entity must be visible to the native button query at "+pos);
        LargeButtonBlockEntity.tick(level,pos,level.getBlockState(pos),(LargeButtonBlockEntity)level.getBlockEntity(pos));
        return () -> {
            pig.discard();
            LargeButtonBlockEntity.tick(level,pos,level.getBlockState(pos),(LargeButtonBlockEntity)level.getBlockEntity(pos));
        };
    }
    private static void button(GameTestHelper h,boolean pedestal) {
        var level=h.getLevel(); var pos=h.absolutePos(new BlockPos(5,3,5)); var source=place(level,pos,pedestal);
        var attachments=source.antlineAttachments(pos,"signal");
        h.assertTrue(!attachments.isEmpty(),"Button base exposes physical attachment cells");
        for(var point:attachments) {
            h.assertTrue(point.centered() && SurfacePathfinder.available(level,point),"Mounting-plane attachment is on usable grid");
            var ref=AntlineEndpointResolver.reference(level,point);
            h.assertTrue(ref!=null && ref.position().equals(pos) && ref.port().equals("signal"),"Master and dummy cells resolve the same logical output");
            h.assertTrue(AntlineEndpointResolver.point(level,point.support().above(),Direction.UP,point.position().add(0,.1,0)).equals(point),"Button click preserves actual grid location");
        }
        var lamp=pos.east(9).below(); level.setBlockAndUpdate(lamp,Blocks.REDSTONE_LAMP.defaultBlockState());
        var sink=junction(new SurfacePoint(lamp,Direction.UP,6,6)).withRedstoneRole(AntlineRedstoneRole.OUTPUT);
        var a=endpoint(level,attachments.getFirst()); var b=endpoint(level,attachments.getLast());
        var first=connect(level,a,sink); var second=connect(level,sink,b);
        var timerHolder=AntlineSurfaceItem.holder(level,pos.east(5));
        var timer=new AntlineSurfaceComponent("timer",AntlineSurfaceComponent.Kind.TIMER,
                SurfaceGrid.square(pos.east(5).below(),Direction.UP,1,1,2),Direction.NORTH);
        timerHolder.add(timer);
        var timerNode=endpoint(level,timer.attachments().getLast());
        var reversed=connect(level,timerNode,b);
        h.assertTrue(reversed.fromPort()==timerNode.inputPort() && reversed.toPort()==b.outputPort(),"Drawing from timer to button automatically chooses button output and timer input");
        h.assertTrue(a.redstoneRole()==AntlineRedstoneRole.NONE && b.redstoneRole()==AntlineRedstoneRole.NONE,"Native button output needs no I/O configuration");
        var graphCopy=AntlineGraph.load(AntlineData.get(level).graph(level).save());
        h.assertTrue(graphCopy.nodes().get(a.id()).endpoint().equals(a.endpoint()) && graphCopy.nodes().get(a.id()).point().equals(a.point()),"Graph persistence retains physical anchor and logical button address");
        var release=press(h,pos,pedestal);
        AntlineService.get(level).updateSignals();
        h.assertTrue(level.getBestNeighborSignal(lamp)==15,"Normal press powers both draw directions");
        h.assertTrue(timerHolder.sampleAntline("timer")==15,"Reverse-drawn button connection triggers timer");
        var entity=level.getBlockEntity(pos); var tag=entity.saveWithFullMetadata(level.registryAccess());
        level.removeBlockEntity(pos); level.setBlockEntity(BlockEntity.loadStatic(pos,level.getBlockState(pos),tag,level.registryAccess()));
        AntlineEndpointGeometry.reconcile(level,AntlineData.get(level).graph(level));
        h.assertTrue(((IAntlineButtonSource)level.getBlockEntity(pos)).sampleAntline("signal")==15,"Reload keeps current native output");
        release.run();
        h.runAfterDelay(pedestal?30:6,() -> {
            AntlineService.get(level).updateSignals();
            h.assertTrue(level.getBestNeighborSignal(lamp)==0,"Native release/timeout clears Antlines");
            var graph=AntlineData.get(level).graph(level);
            h.assertTrue(graph.edges().get(first.id()).path().points().getFirst().equals(a.point()),"Reload retains selected physical anchor");
            graph.removeEdge(first.id()); graph.removeEdge(second.id()); graph.removeEdge(reversed.id()); h.succeed();
        });
    }
    @GameTest(template="antline_empty",timeoutTicks=900)
    public static void bothButtonTypesSurviveRealChunkUnloadReload(GameTestHelper h) {
        var level=h.getLevel(); var raw=h.absolutePos(new BlockPos(49152,145,49152));
        var base=new BlockPos((raw.getX()&~15)+4,raw.getY(),(raw.getZ()&~15)+7);
        List<BlockPos> positions=List.of(base,base.east(64));
        List<AntlineEdge> wires=new ArrayList<>();
        for(int i=0;i<2;i++) {
            var pos=positions.get(i); level.setChunkForced(pos.getX()>>4,pos.getZ()>>4,true);
            var source=place(level,pos,i==1);
            var endpoint=endpoint(level,source.antlineAttachments(pos,"signal").getFirst());
            level.setBlockAndUpdate(pos.east(5).below(),Blocks.REDSTONE_LAMP.defaultBlockState());
            wires.add(connect(level,endpoint,junction(new SurfacePoint(pos.east(5).below(),Direction.UP,6,6)).withRedstoneRole(AntlineRedstoneRole.OUTPUT)));
            level.setChunkForced(pos.getX()>>4,pos.getZ()>>4,false);
        }
        h.runAfterDelay(360,() -> {
            for(var pos:positions) h.assertTrue(!level.hasChunkAt(pos),"Button chunk really unloads");
            for(var pos:positions) { level.setChunkForced(pos.getX()>>4,pos.getZ()>>4,true); level.getChunkAt(pos); }
            h.succeedWhen(() -> {
            for(var pos:positions) h.assertTrue(level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(pos)) && level.isPositionEntityTicking(pos),"Reloaded chunk must expose entities before simulating pressure");
            for(int i=0;i<2;i++) {
                var pos=positions.get(i);
                var source=(IAntlineButtonSource)level.getBlockEntity(pos);
                var ref=AntlineEndpointResolver.reference(level,wires.get(i).path().points().getFirst());
                h.assertTrue(ref!=null && AntlineEndpointResolver.available(level,ref),"Reload restores automatic endpoint");
                var release=press(h,pos,i==1);
                h.assertTrue(source.sampleAntline("signal")==15,"Reloaded button "+i+" state="+source.getBlockState()+" native="+source.sampleAntline("signal")+" live="+level.getBlockState(pos));
                AntlineService.get(level).updateSignals();
                h.assertTrue(level.getBestNeighborSignal(pos.east(5).below())==15,"Reloaded button drives its saved network");
                release.run();
                AntlineData.get(level).graph(level).removeEdge(wires.get(i).id());
                level.setChunkForced(pos.getX()>>4,pos.getZ()>>4,false);
            }
            });
        });
    }
    @GameTest(template="antline_empty",timeoutTicks=80)
    public static void allSurfaceCellsKeepGeometryAndShareSingleActivation(GameTestHelper h) {
        var level=h.getLevel();
        for(var kind:AntlineSurfaceComponent.Kind.values()) for(var face:Direction.values()) {
            var support=h.absolutePos(new BlockPos(2048+face.ordinal()*4,120,2048+kind.ordinal()*5));
            level.setBlockAndUpdate(support,Blocks.STONE.defaultBlockState());
            var holder=AntlineSurfaceItem.holder(level,support.relative(face));
            var c=new AntlineSurfaceComponent("shared",kind,SurfaceGrid.square(support,face,1,1,2),new SurfacePoint(support,face,2,2).vAxis());
            if(kind==AntlineSurfaceComponent.Kind.CHECKMARK) c.mode=AntlineSurfaceComponent.Mode.TOGGLE;
            c.duration=40; holder.add(c);
            var graph=AntlineData.get(level).graph(level);
            List<AntlineEdge> wires=new ArrayList<>();
            var input=junction(new SurfacePoint(support,face,2,2)).withRedstoneRole(AntlineRedstoneRole.INPUT);
            for(var point:c.attachments()) {
                h.assertTrue(holder.antlinePoint(holder.getBlockPos(),face,point.position()).equals(point),"Every occupied cell can be clicked without corner snapping");
                var node=endpoint(level,point);
                h.assertTrue(node.endpoint().port().equals("shared"),"Four physical cells share one logical port");
                wires.add(connect(level,input,node));
            }
            List<AntlineEdge> outputs=new ArrayList<>();
            for(int i:new int[]{0,3}) {
                var source=endpoint(level,c.attachments().get(i));
                outputs.add(connect(level,source,junction(new SurfacePoint(support,face,14,i==0?2:14))));
            }
            level.setBlockAndUpdate(support,Blocks.REDSTONE_BLOCK.defaultBlockState()); AntlineService.get(level).updateSignals();
            Map<AntlineSignalEngine.Address,Integer> sources=new HashMap<>();
            for(var node:graph.nodes().values()) if(node.endpoint()!=null && node.endpoint().port().equals("shared"))
                sources.put(new AntlineSignalEngine.Address(node.id(),node.outputPort()),AntlineEndpointResolver.sample(level,node.endpoint()));
            var result=new AntlineSignalEngine(graph,Set.of()).settle(sources);
            for(var output:outputs) h.assertTrue(result.edges().get(output.id())==15,"Two physical output attachments expose the same state");
            h.assertTrue(holder.sampleAntline("shared")==15,"Multiple attachments cause one activation, not four toggles");
            for(var wire:wires) h.assertTrue(graph.edges().get(wire.id()).path().points().getLast().equals(wire.path().points().getLast()),"Reconciliation retains each selected cell");
            var saved=holder.saveWithFullMetadata(level.registryAccess());
            level.removeBlockEntity(holder.getBlockPos()); holder=(AntlineSurfaceBlockEntity)BlockEntity.loadStatic(holder.getBlockPos(),holder.getBlockState(),saved,level.registryAccess()); level.setBlockEntity(holder);
            h.assertTrue(holder.surfaceComponents().size()==1 && holder.sampleAntline("shared")==15,"No duplicated component state after reload");
            graph.removeEdge(wires.getFirst().id()); AntlineService.get(level).updateSignals();
            h.assertTrue(holder.sampleAntline("shared")==15,"Removing one attachment does not interrupt another live input");
            level.setBlockAndUpdate(support,Blocks.STONE.defaultBlockState()); AntlineService.get(level).updateSignals();
            if(kind==AntlineSurfaceComponent.Kind.TIMER) {
                h.assertTrue(holder.component("shared").output(level.getGameTime()+40)==0,"Timer deadline remains intact");
            } else {
                level.setBlockAndUpdate(support,Blocks.REDSTONE_BLOCK.defaultBlockState()); AntlineService.get(level).updateSignals();
                h.assertTrue(holder.sampleAntline("shared")==0,"A second shared rising edge toggles exactly once");
            }
            for(var wire:wires) graph.removeEdge(wire.id());
            for(var output:outputs) graph.removeEdge(output.id());
        }
        h.succeed();
    }
}
