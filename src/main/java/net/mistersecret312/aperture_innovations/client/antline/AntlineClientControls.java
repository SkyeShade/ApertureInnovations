package net.mistersecret312.aperture_innovations.client.antline;

import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.*;
import net.mistersecret312.aperture_innovations.ApertureInnovations;
import net.mistersecret312.aperture_innovations.antline.*;
import net.mistersecret312.aperture_innovations.client.resourcepack.ClientMultiToolVariants;
import net.mistersecret312.aperture_innovations.client.screen.MultiToolScreen;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import net.mistersecret312.aperture_innovations.items.MultiToolItem;
import net.mistersecret312.aperture_innovations.network.ServerboundAntlineActionPacket;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = ApertureInnovations.MODID, value = Dist.CLIENT)
public final class AntlineClientControls
{
    public static final KeyMapping MODE = key("mode",GLFW.GLFW_KEY_M),
            UNDO = key("undo",GLFW.GLFW_KEY_BACKSPACE), CANCEL = key("cancel",GLFW.GLFW_KEY_X),
            PORT = key("port",GLFW.GLFW_KEY_P), DELETE = key("delete",GLFW.GLFW_KEY_DELETE);
    public static SurfacePath preview;
    public static int port = -1;
    private static Object world;
    private static int pendingTicks;
    private static SurfacePoint lastAim;
    private static CompoundTag lastDraft;
    private static KeyMapping key(String name, int key) { return new KeyMapping("key.aperture_innovations.antline."+name,key,"key.categories.aperture_innovations.antline"); }
    public static void register(RegisterKeyMappingsEvent event) { for (KeyMapping key : List.of(MODE,UNDO,CANCEL,PORT,DELETE)) event.register(key); }
    public static ItemStack tool() {
        var player = Minecraft.getInstance().player;
        if (player == null) return ItemStack.EMPTY;
        if (player.getMainHandItem().getItem() instanceof MultiToolItem) return player.getMainHandItem();
        if (player.getOffhandItem().getItem() instanceof MultiToolItem) return player.getOffhandItem();
        return ItemStack.EMPTY;
    }
    public static CompoundTag request(String action) {
        CompoundTag t = new CompoundTag(); t.putString("action",action);
        var level = Minecraft.getInstance().level;
        if (level != null) t.putString("dimension",level.dimension().location().toString());
        t.putLong("revision",ClientAntlineGraphCache.revision);
        if (ClientAntlineGraphCache.draft.hasUUID("session")) {
            t.putUUID("session",ClientAntlineGraphCache.draft.getUUID("session"));
            t.putInt("sequence",ClientAntlineGraphCache.draft.getInt("sequence"));
        }
        return t;
    }
    public static void send(CompoundTag t) { PacketDistributor.sendToServer(new ServerboundAntlineActionPacket(t)); pendingTicks = 10; }
    public static void response() { pendingTicks = 0; }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (world != mc.level) {
            world = mc.level; ClientAntlineGraphCache.clear(); AntlineWorldRenderer.clear(); preview = null; lastAim = null; lastDraft = null; pendingTicks = 0;
            if (mc.level != null && mc.player != null) send(request("resync"));
        }
        if (mc.level == null || mc.player == null) return;
        if (pendingTicks > 0) pendingTicks--;
        ItemStack stack = tool();
        if (stack.isEmpty() || mc.screen != null) {
            if (ClientAntlineGraphCache.draft.hasUUID("session")) { send(request("cancel")); ClientAntlineGraphCache.draft = new CompoundTag(); }
            preview = null; return;
        }
        if (MODE.consumeClick()) send(request("mode"));
        if (PORT.consumeClick()) { port = port == 3 ? -1 : port+1; mc.player.displayClientMessage(
                port < 0 ? Component.translatable("antline.aperture_innovations.port_auto") : Component.translatable("antline.aperture_innovations.port_manual",port == 3 ? "Output" : "Input "+(char)('A'+port)),true); }
        if (AntlineService.drawing(stack)) {
            if (UNDO.consumeClick() && pendingTicks == 0) send(request("undo"));
            if (CANCEL.consumeClick()) send(request("cancel"));
            if (mc.level.getGameTime()%4 == 0) updatePreview();
        } else {
            preview = null;
            if (DELETE.consumeClick()) { var pick = pick(); if (pick != null) { CompoundTag t = request("delete"); t.putUUID("target",pick.id()); t.putBoolean("node",pick.node()); send(t); } }
        }
    }

    @SubscribeEvent public static void click(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (!event.isUseItem() || mc.screen != null || mc.player == null || tool().isEmpty()) return;
        if (AntlineService.drawing(tool())) {
            event.setCanceled(true); event.setSwingHand(false);
            if (pendingTicks > 0) return;
            CompoundTag t = request("click"); t.putBoolean("waypoint",mc.player.isShiftKeyDown()); t.putBoolean("independent",Screen.hasControlDown()); t.putInt("port",port); send(t);
        } else {
            if (mc.player.isShiftKeyDown()) return;
            if (!Screen.hasControlDown() && openSurface()) { event.setCanceled(true); event.setSwingHand(false); return; }
            var pick = pick();
            if (pick != null) { event.setCanceled(true); event.setSwingHand(false); open(pick); }
        }
    }
    private static ClientAntlineGraphCache.Pick pick() {
        Minecraft mc = Minecraft.getInstance(); if (mc.player == null) return null;
        Vec3 eye = mc.player.getEyePosition(), end = eye.add(mc.player.getLookAngle().scale(mc.player.blockInteractionRange()));
        if (mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS) end = mc.hitResult.getLocation().add(mc.player.getLookAngle().scale(.03));
        return ClientAntlineGraphCache.pick(eye,end);
    }
    private static void updatePreview() {
        Minecraft mc = Minecraft.getInstance(); CompoundTag draft = ClientAntlineGraphCache.draft;
        if (!draft.hasUUID("session")) { preview = null; lastDraft = null; return; }
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() == HitResult.Type.MISS) { preview = null; return; }
        SurfacePoint aim = AntlineEndpointResolver.point(mc.level,hit.getBlockPos(),hit.getDirection(),hit.getLocation());
        if (!Screen.hasControlDown() && AntlineEndpointResolver.gridPort(mc.level,aim)==null) aim = AntlineAnchors.snap(aim,ClientAntlineGraphCache.NODES.values(),ClientAntlineGraphCache.EDGES.values());
        if (aim.equals(lastAim) && draft == lastDraft) return;
        lastAim = aim; lastDraft = draft;
        List<SurfacePoint> points = new ArrayList<>(); for (Tag tag : draft.getList("points",Tag.TAG_COMPOUND)) points.add(SurfacePoint.load((CompoundTag)tag));
        points.add(aim);
        preview = SurfacePathfinder.find(points,p -> SurfacePathfinder.available(mc.level,p),5000).orElse(null);
    }
    private static void open(ClientAntlineGraphCache.Pick pick) {
        Minecraft mc = Minecraft.getInstance(); ItemStack stack = tool(); MultiToolItem item = (MultiToolItem)stack.getItem();
        AntlineNode node = pick.node() ? ClientAntlineGraphCache.NODES.get(pick.id()) : null;
        AntlineEdge edge = pick.node() ? null : ClientAntlineGraphCache.EDGES.get(pick.id());
        AntlineGraphConfiguration configuration = new AntlineGraphConfiguration(node,edge);
        long revision = ClientAntlineGraphCache.revision;
        AntlineEditorScreen screen = new AntlineEditorScreen(configuration,node,edge,null,
                ClientMultiToolVariants.getMultiToolVariant(item.getVariantKey(stack)),item.getHullColor(stack),item.getGlowColor(stack),values -> {
            CompoundTag t = request("configure"); t.putLong("revision",revision); t.putUUID("target",pick.id()); t.putBoolean("node",pick.node());
            t.put("properties",values); send(t);
        });
        mc.setScreen(screen);
    }
    private static boolean openSurface() {
        Minecraft mc=Minecraft.getInstance();
        if (!(mc.hitResult instanceof BlockHitResult hit)) return false;
        var entity=mc.level.getBlockEntity(hit.getBlockPos());
        AntlineSurfaceComponent component=null;
        if (entity instanceof net.mistersecret312.aperture_innovations.block_entities.AntlineSurfaceBlockEntity holder) {
            Vec3 eye=mc.player.getEyePosition();
            component=holder.hit(eye,eye.add(mc.player.getLookAngle().scale(mc.player.blockInteractionRange()+.03)));
        } else if (entity instanceof IAntlineSurfaceComponent) component=net.mistersecret312.aperture_innovations.items.AntlineSurfaceItem.legacyComponent(mc.level,hit.getBlockPos());
        if(component==null) return false;
        var copy=AntlineSurfaceComponent.load(component.save());
        MultiToolItem item=(MultiToolItem)tool().getItem();
        mc.setScreen(new AntlineEditorScreen(copy,null,null,copy,ClientMultiToolVariants.getMultiToolVariant(item.getVariantKey(tool())),item.getHullColor(tool()),item.getGlowColor(tool()),values -> {
            CompoundTag request=request("surface_configure"); request.putLong("position",hit.getBlockPos().asLong());
            request.putString("port",copy.port); request.put("properties",values); send(request);
        }));
        return true;
    }
}
