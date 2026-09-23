package net.mistersecret312.aperture_innovations.client.antline;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.mistersecret312.aperture_innovations.items.AntlineSurfaceItem;
import net.mistersecret312.aperture_innovations.data.antline.graph.SurfaceGrid;
import net.mistersecret312.aperture_innovations.client.renderer.antline.AntlineComponentVisuals;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** The preview and the item action resolve the exact same footprint, including occupied cells. */
@EventBusSubscriber(modid="aperture_innovations",value=Dist.CLIENT)
public final class AntlineSurfacePlacementPreview {
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        var mc=Minecraft.getInstance();
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || mc.player==null
                || mc.level==null || mc.screen!=null || !(mc.hitResult instanceof BlockHitResult hit)) return;
        InteractionHand hand=mc.player.getMainHandItem().getItem() instanceof AntlineSurfaceItem
                ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        var stack=mc.player.getItemInHand(hand);
        if(!(stack.getItem() instanceof AntlineSurfaceItem item)) return;
        var placement=item.placement(new UseOnContext(mc.level,mc.player,hand,stack,hit));
        var component=placement.component();
        var buffers=mc.renderBuffers().bufferSource();
        var pose=event.getPoseStack(); var camera=event.getCamera().getPosition();
        pose.pushPose(); pose.translate(-camera.x,-camera.y,-camera.z);
        float red=placement.valid() ? .2f : 1, green=placement.valid() ? 1 : .15f;
        for(var cell:component.footprint.points()) {
            var box=new SurfaceGrid.Footprint(cell,1).bounds().inflate(.001);
            LevelRenderer.renderLineBox(pose,buffers.getBuffer(RenderType.lines()),box,red,green,.25f,1);
        }
        // Every occupied cell reaches the same named logical port.
        for(var attachment:component.attachments()) AntlineComponentVisuals.layer(buffers,pose,net.minecraft.core.BlockPos.ZERO,attachment,component.up,
                .12,.045,AntlineMeshBuilder.Texture.CONNECTION.location(false,true),placement.valid()?0x44ff88:0xff3333);
        pose.popPose(); buffers.endBatch(RenderType.lines());
        buffers.endBatch(net.mistersecret312.aperture_innovations.client.PortalRenderTypes.antline(
                AntlineMeshBuilder.Texture.CONNECTION.location(false,true)));
    }
}
