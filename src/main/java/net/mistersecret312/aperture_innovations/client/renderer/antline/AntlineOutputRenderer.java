package net.mistersecret312.aperture_innovations.client.renderer.antline;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.block_entities.AntlineOutputBlockEntity;

public final class AntlineOutputRenderer implements BlockEntityRenderer<AntlineOutputBlockEntity> {
    public AntlineOutputRenderer(BlockEntityRendererProvider.Context context) {}
    @Override public void render(AntlineOutputBlockEntity component, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        boolean active = component.getBlockState().getValue(net.mistersecret312.aperture_innovations.blocks.AntlineOutputBlock.ACTIVE);
        double size = component.gridU() == 8 && component.gridV() == 8 ? .5 : .23;
        var background = AntlineComponentVisuals.checkmarkBackground(active,component.defaultColors);
        var foreground = AntlineComponentVisuals.checkmark(active);
        var anchor = component.surfaceFootprint(component.getBlockPos()).center();
        var up = net.mistersecret312.aperture_innovations.antline.AntlineSurfaceComponent.legacyUp(component.getNormal(),component.getFacing());
        int color = component.defaultColors ? -1 : active ? component.activeColor : component.color;
        AntlineComponentVisuals.layer(buffers,pose,component.getBlockPos(),anchor,up,size,.01,background,color);
        AntlineComponentVisuals.layer(buffers,pose,component.getBlockPos(),anchor,up,size,.011,foreground,-1);
    }
}
