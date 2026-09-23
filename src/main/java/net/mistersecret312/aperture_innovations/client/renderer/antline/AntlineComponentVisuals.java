package net.mistersecret312.aperture_innovations.client.renderer.antline;

import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.client.PortalRenderTypes;
import net.mistersecret312.aperture_innovations.data.antline.graph.SurfacePoint;

/** The same textures and orientation basis serve legacy blocks, grid components, and editor previews. */
public final class AntlineComponentVisuals {
    public record Vertex(Vec3 position, float u, float v) {}
    public static ResourceLocation texture(String path) { return ResourceLocation.fromNamespaceAndPath("aperture_innovations","textures/antline/"+path+".png"); }
    public static ResourceLocation checkmark(boolean active) { return texture("checkmark/tick_"+(active ? "on" : "off")); }
    public static ResourceLocation checkmarkBackground(boolean active, boolean defaults) { return texture("checkmark/tick_"+(active ? "on" : "off")+"_background"+(defaults ? "" : "_generic")); }
    public static ResourceLocation timerBackground(boolean active, boolean defaults) { return texture("timer/timer_background"+(defaults ? active ? "_active" : "" : "_generic")); }
    public static ResourceLocation timer(float fraction) { return texture("timer/timer_"+Math.clamp((int)Math.ceil(fraction*8),0,8)); }
    public static List<Vertex> quad(SurfacePoint anchor, Direction facing, double size, double offset) {
        Vec3 normal = Vec3.atLowerCornerOf(anchor.face().getNormal());
        Direction upDirection = facing.getAxis() == anchor.face().getAxis() ? anchor.vAxis() : facing;
        Vec3 up = Vec3.atLowerCornerOf(upDirection.getNormal()), right = up.cross(normal);
        Vec3 center = anchor.position().add(normal.scale(offset));
        return List.of(new Vertex(center.subtract(right.scale(size/2)).subtract(up.scale(size/2)),0,1),
                new Vertex(center.add(right.scale(size/2)).subtract(up.scale(size/2)),1,1),
                new Vertex(center.add(right.scale(size/2)).add(up.scale(size/2)),1,0),
                new Vertex(center.subtract(right.scale(size/2)).add(up.scale(size/2)),0,0));
    }
    public static void layer(MultiBufferSource buffers, PoseStack pose, BlockPos holder, SurfacePoint point, Direction up,
                             double size, double offset, ResourceLocation texture, int color) {
        layer(buffers,pose,holder,point,up,size,offset,texture,color,255);
    }
    public static void timerLayers(MultiBufferSource buffers, PoseStack pose, BlockPos holder, SurfacePoint point, Direction up,
                                   double size, float fraction) {
        float progress=Math.clamp(fraction,0,1)*8;
        int segment=(int)progress;
        if (segment>0) layer(buffers,pose,holder,point,up,size,.011,texture("timer/timer_"+segment),-1,255);
        if (segment<8) layer(buffers,pose,holder,point,up,size,.0115,texture("timer/timer_"+(segment+1)),-1,(int)((progress-segment)*255));
    }
    private static void layer(MultiBufferSource buffers, PoseStack pose, BlockPos holder, SurfacePoint point, Direction up,
                              double size, double offset, ResourceLocation texture, int color, int alpha) {
        var consumer = buffers.getBuffer(PortalRenderTypes.antline(texture));
        for (var vertex : quad(point,up,size,offset)) {
            Vec3 p = vertex.position().subtract(Vec3.atLowerCornerOf(holder));
            consumer.addVertex(pose.last().pose(),(float)p.x,(float)p.y,(float)p.z).setUv(vertex.u(),vertex.v()).setColor(alpha<<24 | color & 0xffffff);
        }
    }
}
