package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.block_entities.AntlineOutputBlockEntity;
import net.mistersecret312.aperture_innovations.blocks.AntlineOutputBlock;
import net.mistersecret312.aperture_innovations.data.AntlineData;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import net.mistersecret312.aperture_innovations.init.BlockInit;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.event.level.LevelEvent;

@GameTestHolder("aperture_innovations")
@PrefixGameTestTemplate(false)
public final class AntlineRedstoneGameTests {
    private static final String CHANNEL="aperture_innovations:default";
    private static AntlineGraph graph(ServerLevel level) { return AntlineData.get(level).graph(level); }
    private static SurfacePoint point(BlockPos pos) { return new SurfacePoint(pos,Direction.UP,6,6); }
    private static AntlineNode endpoint(ServerLevel level, SurfacePoint point) {
        var ref=AntlineEndpointResolver.reference(level,point);
        if (ref==null) throw new GameTestAssertException("Missing endpoint at "+point);
        return new AntlineNode(UUID.randomUUID(),point,AntlineNode.Kind.ENDPOINT,AntlineNode.ports(AntlineNode.Kind.ENDPOINT),CHANNEL,1,false,ref,AntlineEndpointResolver.port(level,ref).sink() ? AntlineRedstoneRole.OUTPUT : AntlineRedstoneRole.INPUT);
    }
    private static AntlineEdge connect(ServerLevel level, AntlineNode a, AntlineNode b) {
        var g=graph(level);
        int ap=AntlineConnections.select(g,a,-1,AntlineNode.Role.OUTPUT,p -> a.endpoint()==null || AntlineEndpointResolver.supports(level,a.endpoint(),p));
        int bp=AntlineConnections.select(g,b,-1,AntlineNode.Role.INPUT,p -> b.endpoint()==null || AntlineEndpointResolver.supports(level,b.endpoint(),p));
        AntlineConnections.validate(a,ap,b,bp);
        var path=SurfacePathfinder.find(level,List.of(a.point(),b.point())).orElseThrow(() -> new GameTestAssertException("No route"));
        var edge=new AntlineEdge(UUID.randomUUID(),a.id(),ap,b.id(),bp,CHANNEL,path,AntlineStyle.DEFAULT);
        g.connect(a,b,edge); AntlineService.get(level).updateSignals(); return edge;
    }
    private static void floor(ServerLevel level, BlockPos start, int length) {
        for(int x=0;x<=length;x++) level.setBlockAndUpdate(start.east(x),Blocks.STONE.defaultBlockState());
    }
    private static void lit(GameTestHelper h, BlockPos pos, boolean expected) {
        h.assertTrue(h.getLevel().getBlockState(pos).getValue(BlockStateProperties.LIT)==expected,"Lamp at "+pos+" expected "+expected);
    }
    private static void remove(ServerLevel level, AntlineEdge... edges) {
        for(var edge:edges) graph(level).removeEdge(edge.id());
        AntlineService.get(level).updateSignals();
    }

    @GameTest(template="antline_empty",timeoutTicks=100)
    public static void xorAutomaticWorkflowAllFourVanillaInputs(GameTestHelper h) {
        var level=h.getLevel(); var a=h.absolutePos(new BlockPos(2,2,2)); var b=a.east(4); var lamp=a.east(20);
        floor(level,a,20);
        level.setBlockAndUpdate(a,Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(b,Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(lamp,Blocks.REDSTONE_LAMP.defaultBlockState());
        var gate=new AntlineNode(UUID.randomUUID(),point(a.east(12)),AntlineNode.Kind.XOR,AntlineNode.ports(AntlineNode.Kind.XOR),CHANNEL,1,false,null);
        var first=connect(level,endpoint(level,point(a)),gate);
        var second=connect(level,endpoint(level,point(b)),gate);
        var output=connect(level,gate,endpoint(level,point(lamp)));
        h.assertTrue(first.toPort()!=second.toPort(),"Automatic XOR inputs must remain independent");
        for(int av:new int[]{0,1}) for(int bv:new int[]{0,1}) {
            level.setBlockAndUpdate(a,(av==0?Blocks.STONE:Blocks.REDSTONE_BLOCK).defaultBlockState());
            level.setBlockAndUpdate(b,(bv==0?Blocks.STONE:Blocks.REDSTONE_BLOCK).defaultBlockState());
            AntlineService.get(level).updateSignals();
            h.assertTrue(level.getBestNeighborSignal(lamp)==((av^bv)*15),"Incorrect XOR output for "+av+" "+bv);
        }
        remove(level,first,second,output); h.succeed();
    }

    @GameTest(template="antline_empty",timeoutTicks=900)
    public static void realChunkUnloadFailsClosedAndReloadReconnects(GameTestHelper h) {
        var level=h.getLevel(); var base=h.absolutePos(new BlockPos(8192,140,8192));
        var lamp=new BlockPos((base.getX()&~15)+2,base.getY(),(base.getZ()&~15)+6);
        var source=lamp.east(52);
        var sinkChunk=new net.minecraft.world.level.ChunkPos(lamp);
        var sourceChunk=new net.minecraft.world.level.ChunkPos(source);
        level.setChunkForced(sinkChunk.x,sinkChunk.z,true);
        level.setChunkForced(sourceChunk.x,sourceChunk.z,true);
        floor(level,lamp,52);
        level.setBlockAndUpdate(source,Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(lamp,Blocks.REDSTONE_LAMP.defaultBlockState());
        var edge=connect(level,endpoint(level,point(source)),endpoint(level,point(lamp)));
        lit(h,lamp,true);
        level.setChunkForced(sourceChunk.x,sourceChunk.z,false);
        h.runAfterDelay(360,() -> {
            h.assertTrue(!level.hasChunkAt(source),"Source chunk should unload; Antlines must not keep it loaded");
            AntlineService.get(level).updateSignals();
            h.assertTrue(level.getBestNeighborSignal(lamp)==0,"Unloaded source must stop powering the loaded receiver");
            h.assertTrue(graph(level).edges().containsKey(edge.id()),"Chunk unload must preserve the connection");
            level.setChunkForced(sourceChunk.x,sourceChunk.z,true);
            level.getChunk(source);
            h.runAfterDelay(5,() -> {
                AntlineService.get(level).updateSignals(); lit(h,lamp,true);
                remove(level,edge);
                level.setChunkForced(sinkChunk.x,sinkChunk.z,false);
                level.setChunkForced(sourceChunk.x,sourceChunk.z,false);
                h.succeed();
            });
        });
    }

    @GameTest(template="antline_empty",timeoutTicks=100)
    public static void vanillaSourceLongLineAndRemoval(GameTestHelper h) {
        var level=h.getLevel(); var source=h.absolutePos(new BlockPos(2,2,2)); var lamp=source.east(30);
        floor(level,source,30);
        level.setBlockAndUpdate(source,Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(lamp,Blocks.REDSTONE_LAMP.defaultBlockState());
        var edge=connect(level,endpoint(level,point(source)),endpoint(level,point(lamp)));
        lit(h,lamp,true);
        h.assertTrue(level.getBestNeighborSignal(lamp)==15,"Long line must deliver full power");
        level.setBlockAndUpdate(source,Blocks.STONE.defaultBlockState());
        AntlineService.get(level).updateSignals();
        h.assertTrue(level.getBestNeighborSignal(lamp)==0,"Source removal must immediately clear delivered signal");
        h.runAfterDelay(6,() -> { lit(h,lamp,false); remove(level,edge); h.succeed(); });
    }

    @GameTest(template="antline_empty",timeoutTicks=900)
    public static void deletingWhileCheckmarkIsUnloadedClearsItAfterReload(GameTestHelper h) {
        var level=h.getLevel(); var base=h.absolutePos(new BlockPos(16384,140,16384));
        var source=new BlockPos((base.getX()&~15)+2,base.getY(),(base.getZ()&~15)+6);
        var support=source.east(52); var pos=support.above();
        var a=new net.minecraft.world.level.ChunkPos(source); var b=new net.minecraft.world.level.ChunkPos(pos);
        level.setChunkForced(a.x,a.z,true); level.setChunkForced(b.x,b.z,true);
        floor(level,source,52); level.setBlockAndUpdate(source,Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(pos,BlockInit.CHECKMARK.get().defaultBlockState().setValue(AntlineOutputBlock.NORMAL,Direction.UP)
                .setValue(AntlineOutputBlock.GRID_U,2).setValue(AntlineOutputBlock.GRID_V,2));
        var edge=connect(level,endpoint(level,point(source)),endpoint(level,point(support)));
        h.assertTrue(((AntlineOutputBlockEntity)level.getBlockEntity(pos)).signal==15,"Checkmark must start powered");
        level.setChunkForced(b.x,b.z,false);
        h.runAfterDelay(360,() -> {
            h.assertTrue(!level.hasChunkAt(pos),"Receiver chunk must actually unload");
            remove(level,edge);
            h.assertTrue(!graph(level).pendingDisconnects().isEmpty(),"Unloaded disconnect must remain pending");
            var saved=AntlineData.get(level).save(new net.minecraft.nbt.CompoundTag(),level.registryAccess());
            level.getServer().overworld().getDataStorage().set("aperture_innovations-antlines",AntlineData.load(level.getServer(),saved));
            AntlineService.unload(new LevelEvent.Unload(level));
            level.setChunkForced(b.x,b.z,true); level.getChunk(pos);
            h.runAfterDelay(5,() -> {
                AntlineService.get(level).updateSignals();
                h.assertTrue(((AntlineOutputBlockEntity)level.getBlockEntity(pos)).signal==0,"Deleted connection must not leave a saved powered checkmark");
                level.setChunkForced(a.x,a.z,false); level.setChunkForced(b.x,b.z,false); h.succeed();
            });
        });
    }

    @GameTest(template="antline_empty",timeoutTicks=100)
    public static void disconnectReconnectAndSavedDataReload(GameTestHelper h) {
        var level=h.getLevel(); var source=h.absolutePos(new BlockPos(2,2,2)); var lamp=source.east(8);
        floor(level,source,8); level.setBlockAndUpdate(source,Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(lamp,Blocks.REDSTONE_LAMP.defaultBlockState());
        var a=endpoint(level,point(source)); var b=endpoint(level,point(lamp)); var edge=connect(level,a,b);
        lit(h,lamp,true); remove(level,edge);
        h.runAfterDelay(6,() -> {
            lit(h,lamp,false);
            graph(level).connect(a,b,edge); AntlineService.get(level).updateSignals(); lit(h,lamp,true);
            var data=AntlineData.get(level);
            var saved=data.save(new net.minecraft.nbt.CompoundTag(),level.registryAccess());
            // Exercise the actual SavedData serializer and runtime recreation, including a stale powered receiver.
            level.getServer().overworld().getDataStorage().set("aperture_innovations-antlines",AntlineData.load(level.getServer(),saved));
            AntlineService.unload(new LevelEvent.Unload(level));
            AntlineService.get(level).updateSignals(); lit(h,lamp,true);
            h.assertTrue(graph(level).edges().containsKey(edge.id()),"Connection identity lost on reload");
            level.setBlockAndUpdate(source,Blocks.STONE.defaultBlockState());
            AntlineService.get(level).updateSignals();
            h.runAfterDelay(6,() -> { lit(h,lamp,false); remove(level,edge); h.succeed(); });
        });
    }

    @GameTest(template="antline_empty",timeoutTicks=100)
    public static void vanillaNeighborNotificationsUpdateImmediately(GameTestHelper h) {
        var level=h.getLevel(); var support=h.absolutePos(new BlockPos(2,2,2)); var lever=support.above(); var lamp=support.east(8);
        floor(level,support,8);
        var leverState=Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE,net.minecraft.world.level.block.state.properties.AttachFace.FLOOR);
        level.setBlockAndUpdate(lever,leverState); level.setBlockAndUpdate(lamp,Blocks.REDSTONE_LAMP.defaultBlockState());
        var edge=connect(level,endpoint(level,point(support)),endpoint(level,point(lamp)));
        level.setBlockAndUpdate(lever,leverState.setValue(BlockStateProperties.POWERED,true));
        level.updateNeighborsAt(lever,Blocks.LEVER);
        h.assertTrue(level.getBestNeighborSignal(lamp)==15,"A vanilla neighbor notification must propagate without waiting for a graph tick");
        level.removeBlock(lever,false);
        level.updateNeighborsAt(lever,Blocks.LEVER);
        h.assertTrue(level.getBestNeighborSignal(lamp)==0,"Removing a lever must immediately clear the contact");
        h.runAfterDelay(6,() -> { lit(h,lamp,false); remove(level,edge); h.succeed(); });
    }

    @GameTest(template="antline_empty",timeoutTicks=100)
    public static void vanillaSourcePassiveLoopAndHopper(GameTestHelper h) {
        var level=h.getLevel(); var source=h.absolutePos(new BlockPos(2,2,2)); var hopper=source.east(20);
        floor(level,source,20); level.setBlockAndUpdate(source,Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(hopper,Blocks.HOPPER.defaultBlockState());
        var nodes=new ArrayList<AntlineNode>();
        for(int x:new int[]{4,8,12}) nodes.add(new AntlineNode(UUID.randomUUID(),point(source.east(x)),AntlineNode.Kind.JUNCTION,
                AntlineNode.ports(AntlineNode.Kind.JUNCTION),CHANNEL,1,false,null));
        var edges=new ArrayList<AntlineEdge>();
        edges.add(connect(level,endpoint(level,point(source)),nodes.get(0)));
        for(int i=0;i<3;i++) edges.add(connect(level,nodes.get(i),nodes.get((i+1)%3)));
        edges.add(connect(level,nodes.get(2),endpoint(level,point(hopper))));
        h.assertTrue(!level.getBlockState(hopper).getValue(BlockStateProperties.ENABLED),"Antline must lock the vanilla hopper");
        level.setBlockAndUpdate(source,Blocks.STONE.defaultBlockState()); AntlineService.get(level).updateSignals();
        h.assertTrue(level.getBlockState(hopper).getValue(BlockStateProperties.ENABLED),"Passive loop must clear with no source");
        remove(level,edges.toArray(AntlineEdge[]::new)); h.succeed();
    }

    @GameTest(template="antline_empty",timeoutTicks=100)
    public static void checkmarkRotationMirrorAndAllSixFaces(GameTestHelper h) {
        for(Direction normal:Direction.values()) for(int u=1;u<=4;u++) for(int v=1;v<=4;v++) {
            Direction facing=normal.getAxis()==Direction.Axis.Y ? Direction.NORTH : Direction.UP;
            var state=BlockInit.CHECKMARK.get().defaultBlockState().setValue(AntlineOutputBlock.NORMAL,normal)
                    .setValue(AntlineOutputBlock.FACING,facing).setValue(AntlineOutputBlock.GRID_U,u).setValue(AntlineOutputBlock.GRID_V,v);
            var rotated=state;
            for(int i=0;i<4;i++) rotated=rotated.rotate(Rotation.CLOCKWISE_90);
            h.assertTrue(rotated.equals(state),"Four rotations must preserve the exact grid slot");
            for(Mirror mirror:Mirror.values()) h.assertTrue(state.mirror(mirror).mirror(mirror).equals(state),"Mirrors must preserve grid identity");
            var component=new AntlineOutputBlockEntity(BlockPos.ZERO,state);
            var anchor=component.antlinePoint(BlockPos.ZERO,normal,Vec3.ZERO);
            h.assertTrue(anchor.centered(),"New component must use centered grid");
            h.assertTrue(anchor.equals(SurfacePoint.at(anchor.support(),anchor.face(),anchor.position())),"Component snapping must match placement");
            var bounds=state.getShape(h.getLevel(),BlockPos.ZERO).bounds();
            h.assertTrue(bounds.minX>=0 && bounds.minY>=0 && bounds.minZ>=0 && bounds.maxX<=1 && bounds.maxY<=1 && bounds.maxZ<=1,"Component hitbox must stay on its face");
        }
        h.succeed();
    }

    @GameTest(template="antline_empty",timeoutTicks=100)
    public static void multipleSourcesDoNotLatchAConsumer(GameTestHelper h) {
        var level=h.getLevel(); var a=h.absolutePos(new BlockPos(2,2,2)); var b=a.east(4); var lamp=a.east(12);
        floor(level,a,12);
        level.setBlockAndUpdate(a,Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(b,Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(lamp,Blocks.REDSTONE_LAMP.defaultBlockState());
        var sink=endpoint(level,point(lamp));
        var first=connect(level,endpoint(level,point(a)),sink); var second=connect(level,endpoint(level,point(b)),sink);
        level.setBlockAndUpdate(a,Blocks.STONE.defaultBlockState()); AntlineService.get(level).updateSignals(); lit(h,lamp,true);
        level.setBlockAndUpdate(b,Blocks.STONE.defaultBlockState()); AntlineService.get(level).updateSignals();
        h.runAfterDelay(6,() -> { lit(h,lamp,false); remove(level,first,second); h.succeed(); });
    }

    @GameTest(template="antline_empty",timeoutTicks=100)
    public static void repeaterAndComparatorUseVanillaScheduledUpdates(GameTestHelper h) {
        var level=h.getLevel(); var source=h.absolutePos(new BlockPos(2,2,2)); var repeater=source.east(8).above(); var comparator=source.east(16).above();
        floor(level,source,16); level.setBlockAndUpdate(source,Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(repeater,Blocks.REPEATER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.WEST));
        level.setBlockAndUpdate(comparator,Blocks.COMPARATOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.WEST));
        var a=endpoint(level,point(source));
        var first=connect(level,a,endpoint(level,point(repeater.below())));
        var second=connect(level,a,endpoint(level,point(comparator.below())));
        h.runAfterDelay(5,() -> {
            h.assertTrue(level.getBlockState(repeater).getValue(BlockStateProperties.POWERED),"Repeater must receive Antline power");
            h.assertTrue(level.getBlockState(comparator).getValue(BlockStateProperties.POWERED),"Comparator must receive Antline power");
            level.setBlockAndUpdate(source,Blocks.STONE.defaultBlockState()); AntlineService.get(level).updateSignals();
            h.runAfterDelay(5,() -> {
                h.assertTrue(!level.getBlockState(repeater).getValue(BlockStateProperties.POWERED),"Repeater must switch off");
                h.assertTrue(!level.getBlockState(comparator).getValue(BlockStateProperties.POWERED),"Comparator must switch off");
                remove(level,first,second); h.succeed();
            });
        });
    }

    @GameTest(template="antline_empty",timeoutTicks=100)
    public static void checkmarkGridConnectionAndBlockEntityReload(GameTestHelper h) {
        var level=h.getLevel(); var source=h.absolutePos(new BlockPos(2,2,2)); var support=source.east(8); var pos=support.above();
        floor(level,source,8); level.setBlockAndUpdate(source,Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(pos,BlockInit.CHECKMARK.get().defaultBlockState().setValue(AntlineOutputBlock.NORMAL,Direction.UP)
                .setValue(AntlineOutputBlock.GRID_U,2).setValue(AntlineOutputBlock.GRID_V,2));
        var component=(AntlineOutputBlockEntity)level.getBlockEntity(pos);
        var anchor=component.antlinePoint(pos,Direction.UP,Vec3.ZERO);
        h.assertTrue(anchor.equals(point(support)),"Checkmark and line must share grid coordinates");
        var edge=connect(level,endpoint(level,point(source)),endpoint(level,anchor));
        h.assertTrue(component.signal==15,"Checkmark must receive power");
        var tag=component.saveWithFullMetadata(level.registryAccess()); var state=component.getBlockState();
        level.removeBlockEntity(pos);
        var reloaded=net.minecraft.world.level.block.entity.BlockEntity.loadStatic(pos,state,tag,level.registryAccess());
        level.setBlockEntity(reloaded); AntlineService.get(level).updateSignals();
        h.assertTrue(((AntlineOutputBlockEntity)reloaded).signal==15,"Reloaded component must receive current power");
        h.assertTrue(((AntlineOutputBlockEntity)reloaded).antlinePoint(pos,Direction.UP,Vec3.ZERO).equals(anchor),"Grid address lost on reload");
        remove(level,edge); h.assertTrue(((AntlineOutputBlockEntity)reloaded).signal==0,"Disconnect must clear checkmark");
        h.succeed();
    }

    @GameTest(template="antline_empty",timeoutTicks=100)
    public static void missingSupportSuspendsAndRestoresTheSavedConnection(GameTestHelper h) {
        var level=h.getLevel(); var source=h.absolutePos(new BlockPos(2,2,2)); var lamp=source.east(8);
        floor(level,source,8); level.setBlockAndUpdate(source,Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(lamp,Blocks.REDSTONE_LAMP.defaultBlockState());
        var edge=connect(level,endpoint(level,point(source)),endpoint(level,point(lamp)));
        level.removeBlock(source.east(4),false); AntlineService.get(level).updateSignals();
        h.assertTrue(level.getBestNeighborSignal(lamp)==0,"Broken route must fail closed");
        h.assertTrue(graph(level).edges().containsKey(edge.id()),"Unavailable route must not be deleted");
        level.setBlockAndUpdate(source.east(4),Blocks.STONE.defaultBlockState()); AntlineService.get(level).updateSignals();
        lit(h,lamp,true);
        // A vanilla endpoint adapter must not make a full solid obstruction count as an exposed face.
        level.setBlockAndUpdate(source.east(4).above(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        AntlineService.get(level).updateSignals();
        h.assertTrue(level.getBestNeighborSignal(lamp)==0,"A full source block covering the route must obstruct it");
        level.removeBlock(source.east(4).above(),false); AntlineService.get(level).updateSignals();
        h.assertTrue(level.getBestNeighborSignal(lamp)==15,"Removing the obstruction must reconnect the route");
        remove(level,edge); h.succeed();
    }

    @GameTest(template="antline_empty",timeoutTicks=100)
    public static void customDeviceInputIsAggregatedAcrossFaceAliases(GameTestHelper h) {
        var level=h.getLevel(); var source=h.absolutePos(new BlockPos(2,2,2)); var other=source.east(4); var support=source.east(8); var pos=support.above();
        floor(level,source,8); level.setBlockAndUpdate(source,Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(other.above(),Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE,net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        level.setBlockAndUpdate(pos,BlockInit.CHECKMARK.get().defaultBlockState().setValue(AntlineOutputBlock.NORMAL,Direction.UP)
                .setValue(AntlineOutputBlock.GRID_U,2).setValue(AntlineOutputBlock.GRID_V,2));
        var sink=endpoint(level,point(support));
        var aliasRef=new AntlineEndpointRef(level.dimension().location(),pos,Direction.NORTH,"signal");
        var alias=new AntlineNode(UUID.randomUUID(),sink.point(),sink.kind(),sink.ports(),CHANNEL,1,false,aliasRef);
        var first=connect(level,endpoint(level,point(source)),sink);
        var second=connect(level,endpoint(level,point(other)),alias);
        h.assertTrue(((AntlineOutputBlockEntity)level.getBlockEntity(pos)).signal==15,"An unpowered alias must not overwrite a powered device input");
        remove(level,second);
        h.assertTrue(((AntlineOutputBlockEntity)level.getBlockEntity(pos)).signal==15,"Removing one alias must not clear another connection");
        remove(level,first);
        h.assertTrue(((AntlineOutputBlockEntity)level.getBlockEntity(pos)).signal==0,"Removing the final alias must clear the input");
        h.succeed();
    }
}
