package net.mistersecret312.aperture_innovations.client.renderer.antline;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.*;
import net.mistersecret312.aperture_innovations.antline.AntlineSurfaceComponent;
import net.mistersecret312.aperture_innovations.block_entities.AntlineSurfaceBlockEntity;

public final class AntlineSurfaceRenderer implements BlockEntityRenderer<AntlineSurfaceBlockEntity> {
    public AntlineSurfaceRenderer(BlockEntityRendererProvider.Context context) {}
    @Override public void render(AntlineSurfaceBlockEntity holder, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        long now = holder.getLevel().getGameTime();
        for (var c : holder.surfaceComponents()) {
            boolean active = c.output(now) > 0, timer = c.kind == AntlineSurfaceComponent.Kind.TIMER;
            int color = c.defaultColors ? -1 : active ? c.activeColor : c.idleColor;
            var background = timer ? AntlineComponentVisuals.timerBackground(active,c.defaultColors) : AntlineComponentVisuals.checkmarkBackground(active,c.defaultColors);
            AntlineComponentVisuals.layer(buffers,pose,holder.getBlockPos(),c.center(),c.up,c.size(),.01,background,color);
            if (timer && c.mode==AntlineSurfaceComponent.Mode.TIMER) AntlineComponentVisuals.timerLayers(buffers,pose,holder.getBlockPos(),c.center(),c.up,c.size(),c.fraction(now,partial));
            else AntlineComponentVisuals.layer(buffers,pose,holder.getBlockPos(),c.center(),c.up,c.size(),.011,AntlineComponentVisuals.checkmark(active),-1);
        }
    }
}
