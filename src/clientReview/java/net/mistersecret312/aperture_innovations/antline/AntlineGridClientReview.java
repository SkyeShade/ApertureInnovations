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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.*;
import net.mistersecret312.aperture_innovations.block_entities.AntlineSurfaceBlockEntity;
import net.mistersecret312.aperture_innovations.client.antline.*;
import net.mistersecret312.aperture_innovations.client.resourcepack.ClientMultiToolVariant;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import net.mistersecret312.aperture_innovations.init.*;
import net.mistersecret312.aperture_innovations.items.AntlineSurfaceItem;

/** Opt-in real client fixture for the footprint/port correction, excluded from the mod jar. */
final class AntlineGridClientReview {
    private static boolean started,prepared;
    private static volatile boolean ready;
    private static int ticks;
    private static final BlockPos TIMER=new BlockPos(1,81,0), CHECK=new BlockPos(3,81,0), MIXED=new BlockPos(5,81,0);
    static void tick() {
        var mc=Minecraft.getInstance();
        if(!started && mc.screen instanceof TitleScreen) {
            started=true;
            mc.options.guiScale().set(2); mc.options.renderDistance().set(6); mc.options.simulationDistance().set(5);
            mc.options.tutorialStep=net.minecraft.client.tutorial.TutorialSteps.NONE;
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(),1280,800); mc.resizeDisplay();
            var settings=new LevelSettings("Antline grid review",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("antline-grid-"+System.currentTimeMillis(),settings,new WorldOptions(42,false,false),
                    access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),mc.screen);
        }
        if(mc.level==null || mc.player==null) return;
        if(!prepared) { prepared=true; mc.getSingleplayerServer().execute(() -> setup(mc)); }
        if(!ready) return;
        ticks++;
        if(ticks==20) camera(mc,3.5,80.05,-4.3);
        if(ticks==60) shot(mc,"grid-01-centered-and-corners.png");
        if(ticks==70) give(mc,new ItemStack(BlockInit.TIMER.get()));
        if(ticks==90) { camera(mc,1.5,80.15,-2.2); }
        if(ticks==110) aim(mc,new SurfacePoint(TIMER,Direction.NORTH,8,8));
        if(ticks==130) shot(mc,"grid-02-centered-placement-preview.png");
        if(ticks==140) use(mc);
        if(ticks==160) {
            require(component(mc,TIMER)!=null,"Centered timer item placement");
            require(component(mc,TIMER).footprint.column()==1 && component(mc,TIMER).footprint.row()==1,"Centered cursor footprint");
            shot(mc,"grid-03-overlap-rejected-preview.png");
            use(mc);
        }
        if(ticks==180) {
            require(holder(mc,TIMER).surfaceComponents().size()==1,"Overlap does not replace component");
            give(mc,new ItemStack(BlockInit.CHECKMARK.get())); camera(mc,3.5,80.15,-2.2);
        }
        if(ticks==200) aim(mc,new SurfacePoint(CHECK,Direction.NORTH,8,8));
        if(ticks==220) use(mc);
        if(ticks==240) {
            require(component(mc,CHECK)!=null && component(mc,CHECK).center().u()==8,"Centered checkmark placement");
            var tool=new ItemStack(ItemInit.MULTI_TOOL.get()); tool.set(DataComponentInit.ANTLINE_DRAW,true); give(mc,tool);
            camera(mc,1.5,80.15,-2.2);
        }
        if(ticks==260) aim(mc,component(mc,TIMER).center());
        if(ticks==280) click();
        if(ticks==300) {
            require(ClientAntlineGraphCache.draft.hasUUID("session"),"Component starts a wire");
            var first=SurfacePoint.load(ClientAntlineGraphCache.draft.getList("points",10).getCompound(0));
            require(component(mc,TIMER).attachments().contains(first) && first.centered(),"Wire starts at actual occupied grid dot");
            aim(mc,new SurfacePoint(TIMER.below(),Direction.NORTH,2,2));
        }
        if(ticks==320) shot(mc,"grid-04-timer-wire-preview.png");
        if(ticks==340) click();
        if(ticks==360) {
            require(!ClientAntlineGraphCache.draft.hasUUID("session"),"One click finalizes");
            verifyWire(mc,TIMER); shot(mc,"grid-05-timer-connected.png");
            camera(mc,3.5,80.15,-2.2);
        }
        if(ticks==380) aim(mc,component(mc,CHECK).center());
        if(ticks==400) click();
        if(ticks==420) aim(mc,new SurfacePoint(CHECK.below(),Direction.NORTH,14,2));
        if(ticks==440) click();
        if(ticks==460) {
            verifyWire(mc,CHECK); shot(mc,"grid-06-checkmark-connected.png");
            give(mc,new ItemStack(ItemInit.MULTI_TOOL.get()));
            var c=AntlineSurfaceComponent.load(component(mc,TIMER).save());
            mc.setScreen(new AntlineEditorScreen(c,null,null,c,ClientMultiToolVariant.DEFAULT_VARIANT,properties -> {
                var request=AntlineClientControls.request("surface_configure");
                request.putLong("position",TIMER.north().asLong()); request.putString("port",c.port);
                request.put("properties",properties); AntlineClientControls.send(request);
            }));
        }
        if(ticks==480) shot(mc,"grid-07-editor-actual-footprint.png");
        if(ticks==490) {
            var fields=mc.screen.children().stream().filter(w -> w instanceof net.minecraft.client.gui.components.EditBox)
                    .map(w -> (net.minecraft.client.gui.components.EditBox)w).toList();
            fields.getFirst().setValue("0");
            int center=Math.max(mc.screen.width/2,290),top=mc.screen.height/2-98;
            mc.screen.mouseClicked(center-205,top+137,0);
            mc.screen.mouseClicked(center-205,top+137,0);
        }
        if(ticks==500) {
            mc.screen.mouseClicked(Math.max(mc.screen.width/2,290)-175,mc.screen.height/2-98+214,0);
            camera(mc,1.5,80.15,-2.2);
        }
        if(ticks==530) { require(component(mc,TIMER).footprint.column()==0 && component(mc,TIMER).up==Direction.EAST,"Grid and orientation editor apply reached server"); verifyWire(mc,TIMER); aim(mc,component(mc,TIMER).center()); }
        if(ticks==550) {
            shot(mc,"grid-08-moved-rotated-wire.png"); camera(mc,5.5,80.15,-2.2);
            var tool=new ItemStack(ItemInit.MULTI_TOOL.get()); tool.set(DataComponentInit.ANTLINE_DRAW,true); give(mc,tool);
        }
        if(ticks==570) aim(mc,holder(mc,MIXED).component("corner-0").center());
        if(ticks==590) {
            require(mc.hitResult instanceof BlockHitResult && ((BlockHitResult)mc.hitResult).getBlockPos().equals(MIXED.north()),"Corner selection hitbox");
            click();
        }
        if(ticks==610) aim(mc,new SurfacePoint(MIXED.below(),Direction.NORTH,2,2));
        if(ticks==630) click();
        if(ticks==650) verifyWire(mc,MIXED);
        for(int i=1;i<4;i++) {
            if(ticks==650+(i-1)*80) aim(mc,holder(mc,MIXED).component("corner-"+i).center());
            if(ticks==670+(i-1)*80) click();
            if(ticks==690+(i-1)*80) aim(mc,new SurfacePoint(i==1?MIXED.below():MIXED.above(),Direction.NORTH,i%2==0?2:14,i==1?2:14));
            if(ticks==710+(i-1)*80) click();
        }
        if(ticks==890) {
            for(var c:holder(mc,MIXED).surfaceComponents()) require(ClientAntlineGraphCache.NODES.values().stream()
                    .anyMatch(n -> n.endpoint()!=null && n.endpoint().port().equals(c.port) && c.attachments().contains(n.point())),"Each component has an independent wired grid port");
            camera(mc,5.5,80.15,-3.2);
        }
        if(ticks==910) aim(mc,new SurfacePoint(MIXED,Direction.NORTH,8,8));
        if(ticks==930) { shot(mc,"grid-09-multiple-components-connected.png"); aim(mc,holder(mc,MIXED).component("corner-1").center()); }
        if(ticks==950) {
            var hit=(BlockHitResult)mc.hitResult;
            mc.gameMode.startDestroyBlock(hit.getBlockPos(),hit.getDirection());
        }
        if(ticks==970) {
            require(holder(mc,MIXED).surfaceComponents().size()==3 && holder(mc,MIXED).component("corner-1")==null,"Independent aimed removal");
            require(holder(mc,MIXED).component("corner-0")!=null,"Connected neighbor survives");
            shot(mc,"grid-10-independent-removal.png");
            System.out.println("ANTLINE GRID REVIEW PASSED: raw cursor placement, centered components, occupied-dot wire starts, direct finalization, moved/rotated connections, overlap rejection and independent selection/removal");
            mc.stop();
        }
    }
    private static void setup(Minecraft mc) {
        var level=mc.getSingleplayerServer().overworld(); level.setDayTime(6000);
        for(int x=-1;x<8;x++) for(int y=79;y<84;y++) level.setBlockAndUpdate(new BlockPos(x,y,0),Blocks.WHITE_CONCRETE.defaultBlockState());
        var holder=AntlineSurfaceItem.holder(level,MIXED.north());
        for(int i=0;i<4;i++) holder.add(new AntlineSurfaceComponent("corner-"+i,i%2==0?AntlineSurfaceComponent.Kind.TIMER:AntlineSurfaceComponent.Kind.CHECKMARK,
                SurfaceGrid.square(MIXED,Direction.NORTH,(i%2)*2,(i/2)*2,2),Direction.UP));
        var player=mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
        player.getAbilities().flying=true; player.onUpdateAbilities();
        player.teleportTo(level,3.5,80.05,-4.3,0,0); ready=true;
    }
    private static AntlineSurfaceBlockEntity holder(Minecraft mc,BlockPos support) { return (AntlineSurfaceBlockEntity)mc.level.getBlockEntity(support.north()); }
    private static AntlineSurfaceComponent component(Minecraft mc,BlockPos support) { var h=holder(mc,support); return h==null?null:h.surfaceComponents().iterator().next(); }
    private static void give(Minecraft mc,ItemStack stack) {
        mc.getSingleplayerServer().execute(() -> {
            var player=mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
            player.setItemInHand(InteractionHand.MAIN_HAND,stack); player.inventoryMenu.broadcastChanges();
        });
    }
    private static void camera(Minecraft mc,double x,double y,double z) {
        mc.getSingleplayerServer().execute(() -> mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst().teleportTo(mc.getSingleplayerServer().overworld(),x,y,z,0,0));
    }
    private static void aim(Minecraft mc,SurfacePoint point) {
        var delta=point.position().subtract(mc.player.getEyePosition());
        mc.player.setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
        mc.player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y,Math.sqrt(delta.x*delta.x+delta.z*delta.z))));
    }
    private static void use(Minecraft mc) { require(mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,(BlockHitResult)mc.hitResult).consumesAction() || holder(mc,TIMER)!=null,"Item interaction"); }
    private static void click() { var request=AntlineClientControls.request("click"); request.putInt("port",-1); AntlineClientControls.send(request); }
    private static void verifyWire(Minecraft mc,BlockPos support) {
        var c=component(mc,support);
        var node=ClientAntlineGraphCache.NODES.values().stream().filter(n -> n.endpoint()!=null && n.endpoint().position().equals(support.north()) && n.endpoint().port().equals(c.port)).findFirst().orElseThrow();
        require(c.attachments().contains(node.point()) && node.point().centered(),"Node stays on occupied grid dot");
        var wire=ClientAntlineGraphCache.EDGES.values().stream().filter(e -> e.from().equals(node.id())||e.to().equals(node.id())).findFirst().orElseThrow();
        require((wire.from().equals(node.id())?wire.path().points().getFirst():wire.path().points().getLast()).equals(node.point()),"Rendered path matches component port");
    }
    private static void require(boolean value,String message) { if(!value) throw new IllegalStateException(message); }
    private static void shot(Minecraft mc,String name) { Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),m -> System.out.println("ANTLINE GRID: "+m.getString())); }
}
