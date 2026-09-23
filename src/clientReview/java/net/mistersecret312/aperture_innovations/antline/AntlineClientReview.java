package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.mistersecret312.aperture_innovations.client.antline.*;
import net.mistersecret312.aperture_innovations.client.resourcepack.ClientMultiToolVariant;
import net.mistersecret312.aperture_innovations.data.AntlineData;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import net.mistersecret312.aperture_innovations.items.AntlineSurfaceItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid="aperture_innovations",value=Dist.CLIENT)
public final class AntlineClientReview {
    private static boolean started, prepared;
    private static volatile boolean ready;
    private static int ticks;
    private static AntlineNode gate;
    private static AntlineEdge path;
    private static AntlineSurfaceComponent timer;
    private static UUID editedWire;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(Boolean.getBoolean("aperture.antlineGridReview")) { AntlineGridClientReview.tick(); return; }
        Minecraft mc=Minecraft.getInstance();
        if(!started && mc.screen instanceof TitleScreen) {
            started=true;
            mc.options.guiScale().set(2); mc.options.renderDistance().set(6); mc.options.simulationDistance().set(5);
            mc.options.tutorialStep=net.minecraft.client.tutorial.TutorialSteps.NONE;
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(),1280,800);
            mc.resizeDisplay();
            var settings=new LevelSettings("Antline visual review",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("antline-review-"+System.currentTimeMillis(),settings,new WorldOptions(42,false,false),
                    access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),mc.screen);
        }
        if(mc.level==null || mc.player==null) return;
        if(!prepared) {
            prepared=true;
            mc.getSingleplayerServer().execute(() -> setup(mc));
        }
        if(!ready) return;
        ticks++;
        if(ticks==20) mc.getSingleplayerServer().execute(() -> {
            var player=mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
            player.getAbilities().flying=true; player.onUpdateAbilities();
            player.teleportTo(mc.getSingleplayerServer().overworld(),2.5,80.15,-2.2,0,5);
        });
        if(ticks==60) aim(mc,new SurfacePoint(new BlockPos(2,81,0),Direction.NORTH,12,4));
        if(ticks==80) shot(mc,"01-surface-components.png");
        if(ticks==100) {
            editedWire=ClientAntlineGraphCache.EDGES.values().stream().filter(e -> e.to().equals(gate.id()) || e.from().equals(gate.id())).filter(e -> e.toPort()==0).findFirst().orElseThrow().id();
            mc.setScreen(new AntlineEditorScreen(new AntlineGraphConfiguration(gate,null),gate,null,null,ClientMultiToolVariant.DEFAULT_VARIANT,properties -> {
                var request=AntlineClientControls.request("configure"); request.putUUID("target",gate.id()); request.putBoolean("node",true); request.put("properties",properties);
                AntlineClientControls.send(request);
            }));
        }
        if(ticks==120) shot(mc,"02-xor-editor.png");
        if(ticks==130 && mc.screen!=null) {
            int left=Math.max(mc.screen.width/2,290)-110;
            int top=mc.screen.height/2-98;
            mc.screen.mouseClicked(left+30,top+152,0); mc.screen.mouseClicked(left+35,top+86,0);
            org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc.getWindow().getWindow(),(left+35)*mc.getWindow().getGuiScale(),(top+86)*mc.getWindow().getGuiScale());
        }
        if(ticks==149 && mc.screen!=null) {
            org.lwjgl.glfw.GLFW.glfwFocusWindow(mc.getWindow().getWindow());
            double x=(Math.max(mc.screen.width/2,290)-75)*mc.getWindow().getGuiScale();
            double y=(mc.screen.height/2-98+86)*mc.getWindow().getGuiScale();
            org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc.getWindow().getWindow(),x,y);
        }
        if(ticks==152) shot(mc,"03-xor-selection-hover.png");
        if(ticks==155) {
            int center=Math.max(mc.screen.width/2,290), top=mc.screen.height/2-98;
            mc.screen.mouseClicked(center-175,top+214,0);
        }
        if(ticks==165) {
            if(ClientAntlineGraphCache.EDGES.get(editedWire).toPort()!=1) throw new IllegalStateException("Visual port assignment did not reach server");
            System.out.println("ANTLINE REVIEW: visual port assignment reached server and synchronized back");
        }
        if(ticks==170) mc.setScreen(new AntlineEditorScreen(new AntlineGraphConfiguration(null,path),null,path,null,ClientMultiToolVariant.DEFAULT_VARIANT,t -> {}));
        if(ticks==190) shot(mc,"04-path-editor.png");
        if(ticks==210) mc.setScreen(new AntlineEditorScreen(timer,null,null,timer,ClientMultiToolVariant.DEFAULT_VARIANT,t -> {}));
        if(ticks==230) shot(mc,"05-timer-editor.png");
        if(ticks==250) { mc.options.guiScale().set(3); mc.resizeDisplay(); }
        if(ticks==270) shot(mc,"06-small-window-layout.png");
        if(ticks==290) {
            mc.options.guiScale().set(2); mc.resizeDisplay();
            var checkmark=new AntlineSurfaceComponent("preview",AntlineSurfaceComponent.Kind.CHECKMARK,timer.center(),Direction.UP);
            mc.setScreen(new AntlineEditorScreen(checkmark,null,null,checkmark,ClientMultiToolVariant.DEFAULT_VARIANT,t -> {}));
        }
        if(ticks==310) shot(mc,"07-checkmark-editor.png");
        if(ticks==330) {
            var junction=new AntlineNode(gate.id(),gate.point(),AntlineNode.Kind.JUNCTION,AntlineNode.ports(AntlineNode.Kind.JUNCTION),gate.channel(),1,false,null);
            mc.setScreen(new AntlineEditorScreen(new AntlineGraphConfiguration(junction,null),junction,null,null,ClientMultiToolVariant.DEFAULT_VARIANT,t -> {}));
        }
        if(ticks==350) shot(mc,"08-junction-editor.png");
        if(ticks==370) {
            mc.setScreen(null);
            mc.getSingleplayerServer().execute(() -> {
                var player=mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                var stack=new net.minecraft.world.item.ItemStack(net.mistersecret312.aperture_innovations.init.ItemInit.MULTI_TOOL.get());
                stack.set(net.mistersecret312.aperture_innovations.init.DataComponentInit.ANTLINE_DRAW,true);
                player.setItemInHand(InteractionHand.MAIN_HAND,stack); player.inventoryMenu.broadcastChanges();
            });
        }
        if(ticks==390) aim(mc,new SurfacePoint(new BlockPos(1,80,0),Direction.NORTH,6,6));
        if(ticks==410) click();
        if(ticks==430) aim(mc,new SurfacePoint(new BlockPos(3,80,0),Direction.NORTH,6,6));
        if(ticks==450) shot(mc,"09-placement-preview.png");
        if(ticks==470) click();
        if(ticks==490) {
            if(ClientAntlineGraphCache.draft.hasUUID("session")) throw new IllegalStateException("Right-click did not finalize placement");
            shot(mc,"10-placement-finalized.png");
        }
        if(ticks==510) click();
        if(ticks==530) AntlineClientControls.send(AntlineClientControls.request("cancel"));
        if(ticks==550) {
            if(ClientAntlineGraphCache.draft.hasUUID("session")) throw new IllegalStateException("Cancel retained a draft");
            System.out.println("ANTLINE REVIEW: immediate placement and cancellation passed");
            aim(mc,new SurfacePoint(new BlockPos(2,81,0),Direction.NORTH,12,4));
        }
        if(ticks==570) {
            if(!(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit)) throw new IllegalStateException("Component hitbox missed");
            mc.gameMode.startDestroyBlock(hit.getBlockPos(),hit.getDirection());
        }
        if(ticks==590) {
            var holder=(net.mistersecret312.aperture_innovations.block_entities.AntlineSurfaceBlockEntity)mc.level.getBlockEntity(new BlockPos(2,81,-1));
            if(holder==null || holder.surfaceComponents().size()!=3 || holder.component("review-1")!=null) throw new IllegalStateException("Independent component removal failed");
            shot(mc,"11-independent-removal.png");
            System.out.println("ANTLINE REVIEW: aimed component removed through client/server interaction; three neighbors preserved");
            mc.getSingleplayerServer().execute(() -> {
                var level=mc.getSingleplayerServer().overworld(); var support=new BlockPos(10,81,0);
                level.setBlockAndUpdate(support,Blocks.WHITE_CONCRETE.defaultBlockState());
                for(Direction face:Direction.values()) {
                    var holderFace=AntlineSurfaceItem.holder(level,support.relative(face));
                    for(int i=0;i<2;i++) {
                        var c=new AntlineSurfaceComponent("face-"+i,AntlineSurfaceComponent.Kind.CHECKMARK,new SurfacePoint(support,face,4+i*8,4),AntlineSurfaceComponent.placementUp(face,Direction.NORTH));
                        if(i==1) { c.mode=AntlineSurfaceComponent.Mode.TOGGLE; c.accept(15,level.getGameTime()); }
                        holderFace.add(c);
                    }
                }
            });
        }
        for(int i=0;i<6;i++) {
            Direction face=Direction.values()[i];
            if(ticks==610+i*40) reviewFace(mc,face);
            if(ticks==630+i*40) shot(mc,String.format("%02d-face-%s.png",12+i,face.getName()));
        }
        if(ticks==850) {
            mc.getSingleplayerServer().execute(() -> mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst().getMainHandItem().set(net.mistersecret312.aperture_innovations.init.DataComponentInit.ANTLINE_DRAW,false));
            var state=net.mistersecret312.aperture_innovations.init.BlockInit.LARGE_BUTTON.get().defaultBlockState();
            var block=(net.minecraft.world.level.block.EntityBlock)state.getBlock();
            var entity=block.newBlockEntity(BlockPos.ZERO,state); entity.setLevel(mc.level);
            mc.setScreen(new net.mistersecret312.aperture_innovations.client.screen.MultiToolScreen(state.getBlock().getName(),
                    (net.mistersecret312.aperture_innovations.multitool.IHaveConfiguration)entity,
                    new net.mistersecret312.aperture_innovations.client.screen.renderers.BlockEntityPreviewRenderer(state,entity,mc.level.registryAccess()),
                    ClientMultiToolVariant.DEFAULT_VARIANT,-1,-1));
        }
        if(ticks==870) shot(mc,"18-large-button-reference.png");
        if(ticks==890) {
            var input=gate.withRedstoneRole(AntlineRedstoneRole.INPUT);
            mc.setScreen(new AntlineEditorScreen(new AntlineGraphConfiguration(input,null),input,null,null,ClientMultiToolVariant.DEFAULT_VARIANT,t -> {}));
        }
        if(ticks==910) shot(mc,"19-redstone-input-editor.png");
        if(ticks==930) {
            timer.redstoneRole=AntlineRedstoneRole.OUTPUT;
            mc.setScreen(new AntlineEditorScreen(timer,null,null,timer,ClientMultiToolVariant.DEFAULT_VARIANT,t -> {}));
        }
        if(ticks==950) shot(mc,"20-redstone-output-editor.png");
        if(ticks==970 && mc.screen!=null) {
            int center=Math.max(mc.screen.width/2,290), top=mc.screen.height/2-98;
            mc.screen.mouseClicked(center,top+215,0);
        }
        if(ticks==990) shot(mc,"21-active-timer-preview.png");
        if(ticks==1010) {
            mc.setScreen(null);
            mc.getSingleplayerServer().execute(() -> {
                var player=mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                player.teleportTo(mc.getSingleplayerServer().overworld(),2.5,80.15,-2.2,0,5);
            });
        }
        if(ticks==1030) {
            var holder=(net.mistersecret312.aperture_innovations.block_entities.AntlineSurfaceBlockEntity)mc.level.getBlockEntity(new BlockPos(2,81,-1));
            var copy=AntlineSurfaceComponent.load(holder.component("review-3").save());
            mc.setScreen(new AntlineEditorScreen(copy,null,null,copy,ClientMultiToolVariant.DEFAULT_VARIANT,properties -> {
                var request=AntlineClientControls.request("surface_configure"); request.putLong("position",holder.getBlockPos().asLong());
                request.putString("port","review-3"); request.put("properties",properties); AntlineClientControls.send(request);
            }));
        }
        if(ticks==1050) {
            int x=Math.max(mc.screen.width/2,290)-205, y=mc.screen.height/2-98;
            mc.screen.mouseClicked(x,y+180,0); // Grid placement is the first settings page.
            // None -> Input -> Output, followed by Countdown -> Follow.
            mc.screen.mouseClicked(x,y+52,0); mc.screen.mouseClicked(x,y+52,0);
            mc.screen.mouseClicked(x,y+94,0);
        }
        if(ticks==1070) shot(mc,"22-configured-follow-timer.png");
        if(ticks==1090) mc.screen.mouseClicked(Math.max(mc.screen.width/2,290)-175,mc.screen.height/2-98+214,0);
        if(ticks==1110) {
            var holder=(net.mistersecret312.aperture_innovations.block_entities.AntlineSurfaceBlockEntity)mc.level.getBlockEntity(new BlockPos(2,81,-1));
            if(holder.component("review-3").redstoneRole!=AntlineRedstoneRole.OUTPUT || holder.component("review-3").mode!=AntlineSurfaceComponent.Mode.FOLLOW)
                throw new IllegalStateException("Surface configuration did not round-trip");
            if(holder.component("review-0").redstoneRole!=AntlineRedstoneRole.NONE) throw new IllegalStateException("Neighbor configuration changed");
            System.out.println("ANTLINE REVIEW: independent surface I/O and timer mode configuration reached server and synchronized back");
            mc.stop();
        }
    }
    private static void reviewFace(Minecraft mc,Direction face) {
        mc.getSingleplayerServer().execute(() -> {
            var player=mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
            var center=new net.minecraft.world.phys.Vec3(10.5,81.5,.5);
            var eye=center.add(net.minecraft.world.phys.Vec3.atLowerCornerOf(face.getNormal()).scale(2.2));
            eye=eye.add(face.getAxis().isVertical() ? new net.minecraft.world.phys.Vec3(0,0,.8) : new net.minecraft.world.phys.Vec3(0,.2,0));
            var delta=center.subtract(eye);
            float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
            float pitch=(float)-Math.toDegrees(Math.atan2(delta.y,Math.sqrt(delta.x*delta.x+delta.z*delta.z)));
            player.teleportTo(mc.getSingleplayerServer().overworld(),eye.x,eye.y-player.getEyeHeight(),eye.z,yaw,pitch);
        });
    }
    private static void aim(Minecraft mc,SurfacePoint point) {
        var delta=point.position().subtract(mc.player.getEyePosition());
        mc.player.setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
        mc.player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y,Math.sqrt(delta.x*delta.x+delta.z*delta.z))));
    }
    private static void click() {
        var request=AntlineClientControls.request("click"); request.putInt("port",-1); request.putBoolean("independent",true);
        AntlineClientControls.send(request);
    }
    private static void shot(Minecraft mc,String name) { Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),message -> System.out.println("ANTLINE REVIEW: "+message.getString())); }
    private static AntlineNode node(SurfacePoint point,AntlineNode.Kind kind) {
        return new AntlineNode(UUID.randomUUID(),point,kind,AntlineNode.ports(kind),"aperture_innovations:default",1,false,null);
    }
    private static void setup(Minecraft mc) {
        var server=mc.getSingleplayerServer(); var level=server.overworld();
        level.setDayTime(6000);
        for(int x=-2;x<8;x++) for(int y=79;y<84;y++) level.setBlockAndUpdate(new BlockPos(x,y,0),Blocks.WHITE_CONCRETE.defaultBlockState());
        var support=new BlockPos(2,81,0); var holder=AntlineSurfaceItem.holder(level,support.north());
        for(int i=0;i<4;i++) {
            var c=new AntlineSurfaceComponent("review-"+i,i<2 ? AntlineSurfaceComponent.Kind.CHECKMARK : AntlineSurfaceComponent.Kind.TIMER,
                    new SurfacePoint(support,Direction.NORTH,4+(i%2)*8,4+(i/2)*8),Direction.UP);
            if(i==1) { c.mode=AntlineSurfaceComponent.Mode.TOGGLE; c.accept(15,level.getGameTime()); }
            holder.add(c); if(i==3) timer=AntlineSurfaceComponent.load(c.save());
        }
        var graph=AntlineData.get(level).graph(level);
        gate=node(new SurfacePoint(new BlockPos(4,81,0),Direction.NORTH,6,6),AntlineNode.Kind.XOR);
        for(int i=0;i<3;i++) {
            var other=node(new SurfacePoint(new BlockPos(i==2?6:0,80+i,0),Direction.NORTH,6,6),AntlineNode.Kind.JUNCTION);
            var route=SurfacePathfinder.find(level,List.of(other.point(),gate.point())).orElseThrow();
            var edge=new AntlineEdge(UUID.randomUUID(),other.id(),0,gate.id(),i==2?3:i,gate.channel(),route,AntlineStyle.DEFAULT);
            graph.connect(other,gate,edge); path=edge;
        }
        AntlineService.get(level).updateSignals();
        var player=server.getPlayerList().getPlayers().getFirst();
        player.setItemInHand(InteractionHand.MAIN_HAND,new net.minecraft.world.item.ItemStack(net.mistersecret312.aperture_innovations.init.ItemInit.MULTI_TOOL.get()));
        player.inventoryMenu.broadcastChanges();
        player.teleportTo(level,2.5,80.15,-2.2,0,5);
        ready=true;
    }
}
