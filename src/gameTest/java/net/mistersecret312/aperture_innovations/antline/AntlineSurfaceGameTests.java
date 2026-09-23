package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.block_entities.AntlineSurfaceBlockEntity;
import net.mistersecret312.aperture_innovations.data.AntlineData;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import net.mistersecret312.aperture_innovations.init.BlockInit;
import net.mistersecret312.aperture_innovations.items.AntlineSurfaceItem;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("aperture_innovations")
@PrefixGameTestTemplate(false)
public final class AntlineSurfaceGameTests {
    @GameTest(template="antline_empty",timeoutTicks=80)
    public static void poweredDustCannotBecomeItsOwnExternalSource(GameTestHelper h) {
        var level=h.getLevel(); var start=h.absolutePos(new BlockPos(2,2,2)); var edge=route(level,start,25);
        var source=start.east(5); var dust=start.east(15).above(); var lamp=start.east(22);
        level.setBlockAndUpdate(lamp,Blocks.REDSTONE_LAMP.defaultBlockState());
        level.setBlockAndUpdate(dust,Blocks.REDSTONE_WIRE.defaultBlockState());
        level.setBlockAndUpdate(source,Blocks.REDSTONE_BLOCK.defaultBlockState()); AntlineService.get(level).updateSignals();
        configure(level,source,AntlineRedstoneRole.INPUT); configure(level,lamp,AntlineRedstoneRole.OUTPUT);
        configure(level,dust.below(),AntlineRedstoneRole.OUTPUT);
        h.assertTrue(level.getBestNeighborSignal(lamp)==15,"Initial native source must power the configured output");
        h.runAfterDelay(5,() -> {
            level.setBlockAndUpdate(source,Blocks.STONE.defaultBlockState());
            h.runAfterDelay(8,() -> {
                h.assertTrue(level.getBestNeighborSignal(lamp)==0,"Powered dust must not latch the network after external power disappears");
                h.assertTrue(level.getBlockState(dust).getValue(BlockStateProperties.POWER)==0,"Dust must settle off through normal neighbor updates");
                AntlineData.get(level).graph(level).removeEdge(edge.id()); h.succeed();
            });
        });
    }
    @GameTest(template="antline_empty",timeoutTicks=40)
    public static void actualItemsPlaceSeparateAnchorsAndRejectAnOccupiedAnchor(GameTestHelper h) {
        var level=h.getLevel(); var support=h.absolutePos(new BlockPos(3,2,3));
        level.setBlockAndUpdate(support,Blocks.STONE.defaultBlockState());
        for(int i=0;i<4;i++) {
            var stack=new net.minecraft.world.item.ItemStack(i<2 ? BlockInit.CHECKMARK.get() : BlockInit.TIMER.get());
            var anchor=new SurfacePoint(support,Direction.UP,4+(i%2)*8,4+(i/2)*8);
            var hit=new net.minecraft.world.phys.BlockHitResult(anchor.position(),Direction.UP,support,false);
            var context=new net.minecraft.world.item.context.UseOnContext(level,null,net.minecraft.world.InteractionHand.MAIN_HAND,stack,hit);
            h.assertTrue(stack.getItem().useOn(context).consumesAction(),"Component item placement should succeed at a free grid anchor");
        }
        var holder=(AntlineSurfaceBlockEntity)level.getBlockEntity(support.above());
        h.assertTrue(holder.surfaceComponents().size()==4,"Two checkmarks and two timers should share one face");
        var stack=new net.minecraft.world.item.ItemStack(BlockInit.TIMER.get());
        var hit=new net.minecraft.world.phys.BlockHitResult(new SurfacePoint(support,Direction.UP,2,6).position(),Direction.UP,support,false);
        var context=new net.minecraft.world.item.context.UseOnContext(level,null,net.minecraft.world.InteractionHand.MAIN_HAND,stack,hit);
        h.assertTrue(stack.getItem().useOn(context)==net.minecraft.world.InteractionResult.FAIL,"An occupied grid anchor must reject placement");
        h.assertTrue(holder.surfaceComponents().size()==4,"Rejected placement must preserve existing components");
        var player=h.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);
        var timer=holder.surfaceComponents().stream().filter(c -> c.kind==AntlineSurfaceComponent.Kind.TIMER).findFirst().orElseThrow();
        int duration=timer.duration;
        var timerHit=new net.minecraft.world.phys.BlockHitResult(timer.center().position(),Direction.UP,holder.getBlockPos(),false);
        var interaction=holder.getBlockState().useItemOn(new net.minecraft.world.item.ItemStack(BlockInit.CHECKMARK.get()),level,player,net.minecraft.world.InteractionHand.MAIN_HAND,timerHit);
        h.assertTrue(interaction==net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION && timer.duration==duration,
                "Placing a component must not invoke an existing timer's empty-hand duration adjustment");
        h.succeed();
    }

    @GameTest(template="antline_empty",timeoutTicks=900)
    public static void multipleComponentsSurviveRealChunkUnloadAndDeferredDisconnect(GameTestHelper h) {
        var level=h.getLevel(); var base=h.absolutePos(new BlockPos(32768,140,32768));
        var start=new BlockPos((base.getX()&~15)+2,base.getY(),(base.getZ()&~15)+6); var support=start.east(52);
        var sourceChunk=new net.minecraft.world.level.ChunkPos(start); var targetChunk=new net.minecraft.world.level.ChunkPos(support);
        level.setChunkForced(sourceChunk.x,sourceChunk.z,true); level.setChunkForced(targetChunk.x,targetChunk.z,true);
        for(int i=0;i<=52;i++) level.setBlockAndUpdate(start.east(i),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(start,Blocks.REDSTONE_BLOCK.defaultBlockState());
        var holder=AntlineSurfaceItem.holder(level,support.above()); var graph=AntlineData.get(level).graph(level); var source=junction(start).withRedstoneRole(AntlineRedstoneRole.INPUT);
        List<AntlineEdge> edges=new ArrayList<>();
        for(int i=0;i<2;i++) {
            var c=new AntlineSurfaceComponent("c"+i,i==0?AntlineSurfaceComponent.Kind.CHECKMARK:AntlineSurfaceComponent.Kind.TIMER,SurfaceGrid.square(support,Direction.UP,i*2,1,2),Direction.NORTH);
            c.mode=AntlineSurfaceComponent.Mode.FOLLOW; holder.add(c);
            var target=new AntlineNode(UUID.randomUUID(),c.anchor(),AntlineNode.Kind.ENDPOINT,AntlineNode.ports(AntlineNode.Kind.ENDPOINT),source.channel(),1,false,AntlineEndpointResolver.reference(level,c.anchor()));
            var edge=new AntlineEdge(UUID.randomUUID(),source.id(),0,target.id(),0,source.channel(),SurfacePathfinder.find(level,List.of(source.point(),c.anchor())).orElseThrow(),AntlineStyle.DEFAULT);
            graph.connect(source,target,edge); edges.add(edge);
        }
        AntlineService.get(level).updateSignals();
        h.assertTrue(holder.sampleAntline("c0")==15 && holder.sampleAntline("c1")==15,"Both independent ports must conduct");
        level.setChunkForced(targetChunk.x,targetChunk.z,false);
        h.runAfterDelay(360,() -> {
            h.assertTrue(!level.hasChunkAt(support),"Surface holder's chunk must really unload");
            AntlineData.get(level).graph(level).removeEdge(edges.getFirst().id());
            var data=AntlineData.get(level); var saved=data.save(new net.minecraft.nbt.CompoundTag(),level.registryAccess());
            level.getServer().overworld().getDataStorage().set("aperture_innovations-antlines",AntlineData.load(level.getServer(),saved));
            AntlineService.unload(new net.neoforged.neoforge.event.level.LevelEvent.Unload(level));
            level.setChunkForced(targetChunk.x,targetChunk.z,true); level.getChunkAt(support);
            h.runAfterDelay(5,() -> {
                var restored=(AntlineSurfaceBlockEntity)level.getBlockEntity(support.above());
                h.assertTrue(restored!=null && restored.surfaceComponents().size()==2,"Both component anchors must survive chunk reload");
                for(int i=0;i<2;i++) {
                    var c=restored.component("c"+i);
                    h.assertTrue(c.footprint.equals(SurfaceGrid.square(support,Direction.UP,i*2,1,2)),"Exact non-quadrant footprint survives real chunk reload");
                    if(i==1) h.assertTrue(AntlineData.get(level).graph(level).edges().get(edges.get(i).id()).path().points().getLast().equals(c.anchor()),"Reloaded wire ends at persisted occupied dot");
                }
                h.assertTrue(restored.sampleAntline("c0")==0 && restored.sampleAntline("c1")==15,"Deferred disconnect must clear only the removed connection: "+restored.sampleAntline("c0")+", "+restored.sampleAntline("c1"));
                AntlineData.get(level).graph(level).removeEdge(edges.get(1).id()); AntlineService.get(level).updateSignals();
                level.setChunkForced(targetChunk.x,targetChunk.z,false); level.setChunkForced(sourceChunk.x,sourceChunk.z,false); h.succeed();
            });
        });
    }
    @GameTest(template="antline_empty",timeoutTicks=80)
    public static void everyFootprintUsesRawCursorAndRepairsConnectedMoves(GameTestHelper h) {
        var level=h.getLevel();
        for(var face:Direction.values()) for(int col=0;col<3;col++) for(int row=0;row<3;row++) {
            var support=h.absolutePos(new BlockPos(4096+face.ordinal()*5,120+row*3,4096+col*3));
            level.setBlockAndUpdate(support,Blocks.STONE.defaultBlockState());
            var footprint=SurfaceGrid.square(support,face,col,row,2);
            var stack=new net.minecraft.world.item.ItemStack((col+row)%2==0 ? BlockInit.TIMER.get() : BlockInit.CHECKMARK.get());
            var hit=new net.minecraft.world.phys.BlockHitResult(footprint.center().position(),face,support,false);
            var context=new net.minecraft.world.item.context.UseOnContext(level,null,net.minecraft.world.InteractionHand.MAIN_HAND,stack,hit);
            h.assertTrue(stack.getItem().useOn(context).consumesAction(),"All nine cursor-based placements must fit");
            var holder=(AntlineSurfaceBlockEntity)level.getBlockEntity(support.relative(face));
            var component=holder.surfaceComponents().iterator().next();
            h.assertTrue(component.footprint.equals(footprint),"Cursor resolves exact footprint, including center");
            h.assertTrue(holder.antlinePoint(holder.getBlockPos(),face,component.center().position()).equals(component.attachment(component.center().position())),"Clicking the component returns its occupied port dot");
            var normal=Vec3.atLowerCornerOf(face.getNormal());
            h.assertTrue(holder.hit(component.center().position().add(normal.scale(2)),component.center().position().subtract(normal))==component,"Independent footprint hitbox");
            var other=nodeAt(new SurfacePoint(support,face,14,14));
            var endpoint=new AntlineNode(UUID.randomUUID(),component.center(),AntlineNode.Kind.ENDPOINT,AntlineNode.ports(AntlineNode.Kind.ENDPOINT),
                    other.channel(),1,false,AntlineEndpointResolver.reference(level,component.anchor()));
            var graph=AntlineData.get(level).graph(level);
            var edge=new AntlineEdge(UUID.randomUUID(),endpoint.id(),0,other.id(),0,other.channel(),
                    SurfacePathfinder.find(level,List.of(endpoint.point(),other.point())).orElseThrow(),AntlineStyle.DEFAULT);
            graph.connect(endpoint,other,edge);
            AntlineEndpointGeometry.reconcile(level,graph);
            h.assertTrue(graph.edges().get(edge.id()).path().points().getFirst().equals(component.attachment(component.center().position())),"Saved center endpoint is repaired to occupied dot");
            var moved=AntlineSurfaceComponent.load(component.save());
            var properties=AntlineGraphConfiguration.encode(Map.of("grid_column",1,"grid_row",1,"duration_ticks",73,
                    "orientation",net.minecraft.resources.ResourceLocation.parse("aperture_innovations:"+component.up.getOpposite().getName())));
            AntlineGraphConfiguration.apply(moved,properties,level.registryAccess());
            var movedPoint=component.movedAttachment(graph.nodes().get(endpoint.id()).point(),moved);
            holder.configure(moved);
            h.assertTrue(graph.nodes().get(endpoint.id()).point().equals(movedPoint),"Moving and rotating updates connected node");
            h.assertTrue(graph.edges().get(edge.id()).path().points().getFirst().equals(movedPoint),"Moving and rotating updates rendered path");
            var saved=holder.saveWithFullMetadata(level.registryAccess());
            var reloaded=(AntlineSurfaceBlockEntity)BlockEntity.loadStatic(holder.getBlockPos(),holder.getBlockState(),saved,level.registryAccess());
            h.assertTrue(reloaded.component(component.port).footprint.equals(moved.footprint) && reloaded.component(component.port).duration==(component.kind==AntlineSurfaceComponent.Kind.TIMER ? 73 : component.duration),"Exact moved placement and configuration survive reload");
            graph.removeEdge(edge.id());
        }
        h.succeed();
    }
    private static AntlineNode nodeAt(SurfacePoint point) {
        return new AntlineNode(UUID.randomUUID(),point,AntlineNode.Kind.JUNCTION,AntlineNode.ports(AntlineNode.Kind.JUNCTION),"aperture_innovations:default",1,false,null);
    }
    private static void configure(ServerLevel level,BlockPos pos,AntlineRedstoneRole role) {
        var graph=AntlineData.get(level).graph(level);
        var node=junction(pos).withRedstoneRole(role);
        var existing=graph.nodes().values().stream().filter(n -> n.point().equals(node.point())).findFirst();
        if (existing.isPresent()) graph.replaceNode(existing.get().withRedstoneRole(role));
        else {
            var edge=graph.edges().values().stream().filter(e -> e.path().points().contains(node.point())).findFirst().orElseThrow();
            graph.splitEdge(edge.id(),List.of(node));
        }
        AntlineService.get(level).updateSignals();
    }
    private static SurfacePoint point(BlockPos pos) { return new SurfacePoint(pos,Direction.UP,6,6); }
    private static AntlineNode junction(BlockPos pos) {
        return new AntlineNode(UUID.randomUUID(),point(pos),AntlineNode.Kind.JUNCTION,AntlineNode.ports(AntlineNode.Kind.JUNCTION),"aperture_innovations:default",1,false,null);
    }
    private static AntlineEdge route(ServerLevel level,BlockPos start,int length) {
        for(int x=0;x<=length;x++) level.setBlockAndUpdate(start.east(x),Blocks.STONE.defaultBlockState());
        var a=junction(start); var b=junction(start.east(length));
        var path=SurfacePathfinder.find(level,List.of(a.point(),b.point())).orElseThrow();
        var edge=new AntlineEdge(UUID.randomUUID(),a.id(),0,b.id(),0,a.channel(),path,AntlineStyle.DEFAULT);
        AntlineData.get(level).graph(level).connect(a,b,edge); return edge;
    }
    @GameTest(template="antline_empty",timeoutTicks=100)
    public static void ordinaryCrossingsAreInertUntilExplicitlyConfigured(GameTestHelper h) {
        var level=h.getLevel(); var start=h.absolutePos(new BlockPos(2,2,2));
        var edge=route(level,start,30); var lamp=start.east(20); var piston=start.east(25);
        level.setBlockAndUpdate(lamp,Blocks.REDSTONE_LAMP.defaultBlockState());
        level.setBlockAndUpdate(piston,Blocks.PISTON.defaultBlockState().setValue(BlockStateProperties.FACING,Direction.SOUTH));
        var source=start.east(12).above();
        level.setBlockAndUpdate(source,Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE,net.minecraft.world.level.block.state.properties.AttachFace.FLOOR).setValue(BlockStateProperties.POWERED,true));
        AntlineService.get(level).updateSignals();
        h.assertTrue(level.getBestNeighborSignal(lamp)==0,"An unconfigured crossing must not sample the lever");
        configure(level,source.below(),AntlineRedstoneRole.INPUT);
        h.assertTrue(level.getBestNeighborSignal(lamp)==0,"An active line must not power an unconfigured lamp");
        h.assertTrue(!level.getBlockState(piston).getValue(BlockStateProperties.EXTENDED),"An active line must not power an unconfigured piston");
        configure(level,lamp,AntlineRedstoneRole.OUTPUT); configure(level,piston,AntlineRedstoneRole.OUTPUT);
        h.assertTrue(level.getBestNeighborSignal(lamp)==15,"An explicitly configured output must expose strength 15");
        h.runAfterDelay(3,() -> {
            h.assertTrue(level.getBlockState(piston).getValue(BlockStateProperties.EXTENDED),"A piston under the route must extend");
            level.removeBlock(source,false);
            h.runAfterDelay(6,() -> {
                h.assertTrue(!level.getBlockState(lamp).getValue(BlockStateProperties.LIT),"Source removal must turn the lamp off");
                h.assertTrue(!level.getBlockState(piston).getValue(BlockStateProperties.EXTENDED),"Source removal must retract the piston");
                h.assertTrue(level.getBestNeighborSignal(lamp)==0,"The route must not feed its own supporting blocks back into the input");
                AntlineData.get(level).graph(level).removeEdge(edge.id()); h.succeed();
            });
        });
    }
    @GameTest(template="antline_empty",timeoutTicks=100)
    public static void buttonTorchRepeaterComparatorAndMultipleContacts(GameTestHelper h) {
        var level=h.getLevel(); var start=h.absolutePos(new BlockPos(2,2,2)); var edge=route(level,start,28);
        var lamp=start.east(25); level.setBlockAndUpdate(lamp,Blocks.REDSTONE_LAMP.defaultBlockState());
        var button=start.east(4).above(); var torch=start.east(10).above();
        level.setBlockAndUpdate(button,Blocks.STONE_BUTTON.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE,net.minecraft.world.level.block.state.properties.AttachFace.FLOOR).setValue(BlockStateProperties.POWERED,true));
        configure(level,button.below(),AntlineRedstoneRole.INPUT); configure(level,torch.below(),AntlineRedstoneRole.INPUT);
        configure(level,start.east(15),AntlineRedstoneRole.INPUT); configure(level,start.east(20),AntlineRedstoneRole.INPUT);
        configure(level,lamp,AntlineRedstoneRole.OUTPUT);
        h.assertTrue(level.getBestNeighborSignal(lamp)==15,"Explicit button input must power network");
        level.setBlockAndUpdate(torch,Blocks.REDSTONE_TORCH.defaultBlockState()); level.removeBlock(button,false);
        AntlineService.get(level).updateSignals(); h.assertTrue(level.getBestNeighborSignal(lamp)==15,"Second source must keep network powered");
        level.removeBlock(torch,false);
        var repeater=start.east(15).above(); var comparator=start.east(20).above();
        level.setBlockAndUpdate(repeater,Blocks.REPEATER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH));
        level.setBlockAndUpdate(comparator,Blocks.COMPARATOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH));
        for(var pos:List.of(repeater,comparator)) level.setBlockAndUpdate(pos.north(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.runAfterDelay(5,() -> {
            h.assertTrue(level.getBestNeighborSignal(lamp)==15,"Vanilla scheduled diodes must inject through a middle contact");
            level.removeBlock(repeater.north(),false);
            h.runAfterDelay(5,() -> {
                h.assertTrue(level.getBestNeighborSignal(lamp)==15,"Comparator must remain an independent source");
                level.removeBlock(comparator.north(),false);
                h.runAfterDelay(6,() -> {
                    h.assertTrue(level.getBestNeighborSignal(lamp)==0,"Diode outputs must not latch their own contact");
                    AntlineData.get(level).graph(level).removeEdge(edge.id()); h.succeed();
                });
            });
        });
    }
    @GameTest(template="antline_empty",timeoutTicks=40)
    public static void multipleSurfaceKindsHaveIndependentPortsHitboxesRemovalAndReload(GameTestHelper h) {
        var level=h.getLevel(); var support=h.absolutePos(new BlockPos(3,2,3));
        level.setBlockAndUpdate(support,Blocks.STONE.defaultBlockState());
        var holder=AntlineSurfaceItem.holder(level,support.above());
        for(int i=0;i<4;i++) {
            var c=new AntlineSurfaceComponent("c"+i,i<2 ? AntlineSurfaceComponent.Kind.CHECKMARK : AntlineSurfaceComponent.Kind.TIMER,
                    new SurfacePoint(support,Direction.UP,4+(i%2)*8,4+(i/2)*8),Direction.NORTH);
            h.assertTrue(holder.add(c),"Distinct anchors on the same face must be accepted");
            var ref=AntlineEndpointResolver.reference(level,c.anchor());
            h.assertTrue(ref!=null && ref.port().equals(c.port),"Automatic resolution must find this anchor's named port");
            Vec3 center=c.anchor().position();
            h.assertTrue(holder.hit(center.add(0,2,0),center.add(0,-1,0))==c,"Hit testing must select only the aimed component");
        }
        var original=holder.component("c0");
        var overlapping=original.relocated(SurfaceGrid.square(support,Direction.UP,1,1,2),Direction.NORTH);
        boolean rejected=false;
        try { holder.configure(overlapping); } catch(IllegalArgumentException expected) { rejected=true; }
        h.assertTrue(rejected && holder.component("c0").footprint.equals(original.footprint),"Overlapping editor move must not mutate live placement");
        holder.acceptAntline("c0",15); holder.acceptAntline("c2",15);
        h.assertTrue(holder.sampleAntline("c1")==0 && holder.sampleAntline("c3")==0,"Neighbors must not share activation state");
        var saved=holder.saveWithFullMetadata(level.registryAccess()); var state=holder.getBlockState(); var pos=holder.getBlockPos();
        level.removeBlockEntity(pos); var restored=(AntlineSurfaceBlockEntity)BlockEntity.loadStatic(pos,state,saved,level.registryAccess()); level.setBlockEntity(restored);
        h.assertTrue(restored.surfaceComponents().size()==4,"All four components must survive block-entity reload");
        h.assertTrue(restored.sampleAntline("c0")==15 && restored.sampleAntline("c2")==15,"Independent outputs must survive reload");
        restored.remove("c0"); restored.remove("c2");
        h.assertTrue(restored.surfaceComponents().size()==2 && level.getBlockEntity(pos)==restored,"Removing entries must preserve both remaining neighbors");
        h.succeed();
    }
    @GameTest(template="antline_empty",timeoutTicks=80)
    public static void unpoweredConfiguredOutputClearsSavedLitStateAfterServiceReload(GameTestHelper h) {
        var level=h.getLevel(); var start=h.absolutePos(new BlockPos(2,2,2)); route(level,start,20);
        var lamp=start.east(18); level.setBlockAndUpdate(lamp,Blocks.REDSTONE_LAMP.defaultBlockState());
        configure(level,lamp,AntlineRedstoneRole.OUTPUT);
        AntlineService.unload(new net.neoforged.neoforge.event.level.LevelEvent.Unload(level));
        // Model the native block state saved while powered, with the external source now absent.
        level.setBlock(lamp,Blocks.REDSTONE_LAMP.defaultBlockState().setValue(BlockStateProperties.LIT,true),2);
        AntlineService.get(level).updateSignals();
        h.runAfterDelay(6,() -> {
            h.assertTrue(!level.getBlockState(lamp).getValue(BlockStateProperties.LIT),"A zero output must notify a newly loaded receiver");
            h.succeed();
        });
    }

    @GameTest(template="antline_empty",timeoutTicks=80)
    public static void surfaceIoIsIndependentExplicitDirectionalAndReloadable(GameTestHelper h) {
        var level=h.getLevel(); var support=h.absolutePos(new BlockPos(3,2,3));
        level.setBlockAndUpdate(support,Blocks.STONE.defaultBlockState());
        var holder=AntlineSurfaceItem.holder(level,support.above());
        for(int i=0;i<4;i++) {
            var c=new AntlineSurfaceComponent("io"+i,i%2==0 ? AntlineSurfaceComponent.Kind.CHECKMARK : AntlineSurfaceComponent.Kind.TIMER,
                    new SurfacePoint(support,Direction.UP,4+(i%2)*8,4+(i/2)*8),Direction.NORTH);
            c.mode=AntlineSurfaceComponent.Mode.FOLLOW; holder.add(c);
        }
        var source=support.below(); level.setBlockAndUpdate(source,Blocks.REDSTONE_BLOCK.defaultBlockState());
        AntlineSurfaceBlockEntity.tick(level,holder.getBlockPos(),holder.getBlockState(),holder);
        h.assertTrue(holder.surfaceComponents().stream().noneMatch(c -> c.output(level.getGameTime())>0),"Unconfigured components must ignore native power");
        var configuration=new net.minecraft.nbt.CompoundTag(); configuration.putString("redstone_role","aperture_innovations:input");
        AntlineGraphConfiguration.apply(holder.component("io0"),configuration,level.registryAccess());
        AntlineSurfaceBlockEntity.tick(level,holder.getBlockPos(),holder.getBlockState(),holder);
        h.assertTrue(holder.sampleAntline("io0")==15 && holder.sampleAntline("io1")==0,"Only the configured input activates");
        h.assertTrue(holder.output(Direction.UP)==0,"Input role must not expose vanilla output");
        level.removeBlock(source,false);
        AntlineSurfaceBlockEntity.tick(level,holder.getBlockPos(),holder.getBlockState(),holder);
        h.assertTrue(holder.sampleAntline("io0")==0,"Removing native input must clear the component");
        holder.acceptAntline("io1",15);
        h.assertTrue(holder.output(Direction.UP)==0,"Graph-powered None component must not emit redstone");
        configuration.putString("redstone_role","aperture_innovations:output");
        AntlineGraphConfiguration.apply(holder.component("io1"),configuration,level.registryAccess()); holder.changed();
        h.assertTrue(holder.output(Direction.UP)==15 && holder.output(Direction.NORTH)==0,"Output must expose full power only on its supporting side");
        var saved=holder.saveWithFullMetadata(level.registryAccess()); var pos=holder.getBlockPos(); var state=holder.getBlockState();
        level.removeBlockEntity(pos);
        var restored=(AntlineSurfaceBlockEntity)BlockEntity.loadStatic(pos,state,saved,level.registryAccess()); level.setBlockEntity(restored);
        h.assertTrue(restored.component("io0").redstoneRole==AntlineRedstoneRole.INPUT && restored.component("io1").redstoneRole==AntlineRedstoneRole.OUTPUT
                && restored.component("io2").redstoneRole==AntlineRedstoneRole.NONE,"Independent I/O roles must survive reload");
        restored.acceptAntline("io1",0);
        h.assertTrue(restored.output(Direction.UP)==0,"Graph power removal must clear explicit output");
        h.succeed();
    }

    @GameTest(template="antline_empty",timeoutTicks=40)
    public static void fourOfEitherComponentKindShareOneFace(GameTestHelper h) {
        var level=h.getLevel();
        for(var kind:AntlineSurfaceComponent.Kind.values()) {
            var support=h.absolutePos(new BlockPos(3+kind.ordinal()*3,2,3));
            level.setBlockAndUpdate(support,Blocks.STONE.defaultBlockState());
            var holder=AntlineSurfaceItem.holder(level,support.above());
            for(int i=0;i<4;i++) h.assertTrue(holder.add(new AntlineSurfaceComponent("q"+i,kind,
                    new SurfacePoint(support,Direction.UP,4+(i%2)*8,4+(i/2)*8),Direction.NORTH)),"All four quadrants must fit");
            h.assertTrue(!holder.add(new AntlineSurfaceComponent("overlap",kind,new SurfacePoint(support,Direction.UP,6,6),Direction.NORTH)),
                    "A different anchor inside an occupied 2x2 footprint must be rejected");
        }
        h.succeed();
    }

    @GameTest(template="antline_empty",timeoutTicks=40)
    public static void crowdedLegacyFaceRetainsEveryIndependentCompactEntry(GameTestHelper h) {
        var level=h.getLevel(); var support=h.absolutePos(new BlockPos(3,2,3));
        level.setBlockAndUpdate(support,Blocks.STONE.defaultBlockState());
        var holder=AntlineSurfaceItem.holder(level,support.above());
        var saved=holder.saveWithFullMetadata(level.registryAccess());
        var entries=new net.minecraft.nbt.ListTag();
        for(int i=0;i<5;i++) {
            var c=new AntlineSurfaceComponent("old"+i,AntlineSurfaceComponent.Kind.CHECKMARK,
                    new SurfacePoint(support,Direction.UP,2+(i%4)*4,2+(i/4)*4),Direction.NORTH);
            var entry=c.save(); entry.remove("footprint_version"); entry.remove("footprint"); entry.put("anchor",new SurfacePoint(support,Direction.UP,2+(i%4)*4,2+(i/4)*4).save()); entries.add(entry);
        }
        saved.put("surface_components",entries);
        holder.loadWithComponents(saved,level.registryAccess());
        h.assertTrue(holder.surfaceComponents().size()==5,"Migration must never drop excess legacy entries");
        for(var c:holder.surfaceComponents()) {
            h.assertTrue(c.size()==.25 && c.center().equals(c.anchor()),"Crowded legacy face stays compact");
            h.assertTrue(holder.at(c.anchor())==c,"Original endpoint resolution must remain independent");
            for(var other:holder.surfaceComponents()) if(other!=c)
                h.assertTrue(!c.bounds().intersects(other.bounds()),"Migration must not hide one component beneath another");
        }
        h.succeed();
    }

    @GameTest(template="antline_empty",timeoutTicks=40)
    public static void legacyMigrationKeepsSignalAddressAndState(GameTestHelper h) {
        var level=h.getLevel(); var support=h.absolutePos(new BlockPos(3,2,3)); var pos=support.above();
        level.setBlockAndUpdate(support,Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos,BlockInit.CHECKMARK.get().defaultBlockState().setValue(net.mistersecret312.aperture_innovations.blocks.AntlineOutputBlock.NORMAL,Direction.UP));
        var old=(net.mistersecret312.aperture_innovations.block_entities.AntlineOutputBlockEntity)level.getBlockEntity(pos);
        old.toggleMode=true; old.acceptAntline("signal",15);
        var holder=AntlineSurfaceItem.holder(level,pos);
        h.assertTrue(holder.component("signal")!=null && holder.sampleAntline("signal")==15,"Legacy named port and latched output must survive migration");
        h.assertTrue(holder.component("signal").center().u()==8 && holder.component("signal").anchor().centered(),"Migration must preserve legacy center rather than moving existing wires");
        h.succeed();
    }
}
