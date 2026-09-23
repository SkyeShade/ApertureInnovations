package net.mistersecret312.aperture_innovations.antline;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.ApertureInnovations;
import net.mistersecret312.aperture_innovations.block_entities.AntlineSurfaceBlockEntity;
import net.mistersecret312.aperture_innovations.init.BlockInit;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid = ApertureInnovations.MODID)
public final class AntlineSurfaceInteractions {
    @SubscribeEvent public static void remove(PlayerInteractEvent.LeftClickBlock event) {
        if (!(event.getLevel().getBlockEntity(event.getPos()) instanceof AntlineSurfaceBlockEntity holder)) return;
        event.setCanceled(true);
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()
                || event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START || !event.getLevel().mayInteract(player,event.getPos())) return;
        Vec3 eye = player.getEyePosition();
        var component = holder.hit(eye,eye.add(player.getLookAngle().scale(player.blockInteractionRange()+.03)));
        if (component == null) return;
        holder.remove(component.port);
        var graph = net.mistersecret312.aperture_innovations.data.AntlineData.get(player.serverLevel()).graph(player.serverLevel());
        var ids = graph.nodes().values().stream().filter(n -> n.endpoint()!=null && n.endpoint().position().equals(event.getPos()) && n.endpoint().port().equals(component.port))
                .map(net.mistersecret312.aperture_innovations.data.antline.graph.AntlineNode::id).collect(java.util.stream.Collectors.toSet());
        for (var edge : new java.util.ArrayList<>(graph.edges().values())) if (ids.contains(edge.from()) || ids.contains(edge.to())) graph.removeEdge(edge.id());
        net.mistersecret312.aperture_innovations.data.AntlineData.get(player.serverLevel()).setDirty();
        if (!player.isCreative()) Block.popResource(event.getLevel(),event.getPos(),new ItemStack(component.kind == AntlineSurfaceComponent.Kind.TIMER ? BlockInit.TIMER.get() : BlockInit.CHECKMARK.get()));
        AntlineService.get(player.serverLevel()).updateSignals();
    }
}
