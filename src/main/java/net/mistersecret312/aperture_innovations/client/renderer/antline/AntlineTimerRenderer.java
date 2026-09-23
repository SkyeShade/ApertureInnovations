package net.mistersecret312.aperture_innovations.client.renderer.antline;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.block_entities.AntlineTimerBlockEntity;

public final class AntlineTimerRenderer implements BlockEntityRenderer<AntlineTimerBlockEntity> {
    public AntlineTimerRenderer(BlockEntityRendererProvider.Context context) {}
    @Override public void render(AntlineTimerBlockEntity component, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        boolean active = component.isActive();
        double size = component.surfaceFootprint(component.getBlockPos()).size();
        var background = AntlineComponentVisuals.timerBackground(active,component.defaultColors);
        var anchor = component.surfaceFootprint(component.getBlockPos()).center();
        var up = net.mistersecret312.aperture_innovations.antline.AntlineSurfaceComponent.legacyUp(component.getNormal(),component.getFacing());
        int color = component.defaultColors ? -1 : active ? component.activeColor : component.color;
        AntlineComponentVisuals.layer(buffers,pose,component.getBlockPos(),anchor,up,size,.01,background,color);
        AntlineComponentVisuals.timerLayers(buffers,pose,component.getBlockPos(),anchor,up,size,component.remaining(partial)/component.visualDuration());
    }
}
