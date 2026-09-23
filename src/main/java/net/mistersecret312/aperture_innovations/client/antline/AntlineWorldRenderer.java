package net.mistersecret312.aperture_innovations.client.antline;

import java.util.*;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.ApertureInnovations;
import net.mistersecret312.aperture_innovations.antline.SurfacePathfinder;
import net.mistersecret312.aperture_innovations.client.PortalRenderTypes;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = ApertureInnovations.MODID, value = Dist.CLIENT)
public final class AntlineWorldRenderer
{
    private record Mesh(SurfacePath path, List<AntlineMeshBuilder.Batch> batches) {}
    private static final Map<UUID,Mesh> MESHES = new HashMap<>();
    private static final Map<SurfacePoint,Boolean> AVAILABLE = new HashMap<>();
    private static final Map<AntlineMeshBuilder.Texture,List<RenderType>> TYPES = new EnumMap<>(AntlineMeshBuilder.Texture.class);
    static {
        for (AntlineMeshBuilder.Texture texture : AntlineMeshBuilder.Texture.values())
            TYPES.put(texture,List.of(PortalRenderTypes.antline(texture.location(false,false)),
                    PortalRenderTypes.antline(texture.location(true,false)),PortalRenderTypes.antline(texture.location(false,true))));
    }
    private static Set<Vec3> connections = Set.of();
    private static long nodeRevision = -1;
    private static long availabilityTick = -1;
    private static Mesh preview;
    public static void clear() { MESHES.clear(); AVAILABLE.clear(); connections = Set.of(); preview = null; availabilityTick = -1; nodeRevision = -1; }
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance(); if (mc.level == null) return;
        long tick = mc.level.getGameTime();
        if (tick != availabilityTick) { availabilityTick = tick; AVAILABLE.clear(); }
        boolean topologyChanged = MESHES.keySet().retainAll(ClientAntlineGraphCache.EDGES.keySet());
        for (AntlineEdge edge : ClientAntlineGraphCache.EDGES.values()) {
            Mesh mesh = MESHES.get(edge.id());
            if (mesh == null || !mesh.path().equals(edge.path())) {
                MESHES.put(edge.id(),new Mesh(edge.path(),AntlineMeshBuilder.build(edge.path())));
                topologyChanged = true;
            }
        }
        if (topologyChanged || nodeRevision != ClientAntlineGraphCache.revision) {
            Set<Vec3> points = new HashSet<>(AntlineMeshBuilder.connectionPoints(MESHES.values().stream().map(Mesh::path).toList()));
            ClientAntlineGraphCache.NODES.values().stream().filter(n -> n.kind()!=AntlineNode.Kind.JUNCTION)
                    .forEach(n -> points.add(n.point().position()));
            connections = Set.copyOf(points); nodeRevision = ClientAntlineGraphCache.revision;
        }
        var buffers = mc.renderBuffers().bufferSource(); PoseStack pose = event.getPoseStack(); Vec3 camera = event.getCamera().getPosition();
        pose.pushPose(); pose.translate(-camera.x,-camera.y,-camera.z);
        for (AntlineEdge edge : ClientAntlineGraphCache.EDGES.values()) {
            Mesh mesh = MESHES.get(edge.id());
            boolean active = ClientAntlineGraphCache.SIGNALS.getOrDefault(edge.id(),0)>0;
            AntlineStyle style = edge.style();
            int rgb = style.defaultColors() ? 0xffffff : (active ? style.activeColor() : style.idleColor());
            int alpha = style.alpha();
            boolean fault = ClientAntlineGraphCache.FAULTS.contains(edge.id());
            if (fault) rgb = 0xff4040;
            int variant = style.defaultColors() && !fault ? active ? 1 : 0 : 2;
            draw(event,mesh,buffers,variant,pose,(alpha<<24)|(rgb&0xffffff),camera);
        }
        SurfacePath path = AntlineClientControls.preview;
        if (path != null) {
            if (preview == null || !preview.path().equals(path)) preview = new Mesh(path,AntlineMeshBuilder.build(path));
            draw(event,preview,buffers,2,pose,0x9955ccff,camera);
        } else preview = null;
        pose.popPose(); TYPES.values().forEach(types -> types.forEach(buffers::endBatch));
    }
    private static void draw(RenderLevelStageEvent event, Mesh mesh, MultiBufferSource buffers, int variant, PoseStack pose, int color, Vec3 camera) {
        for (AntlineMeshBuilder.Batch batch : mesh.batches()) {
            if (batch.bounds().getCenter().distanceToSqr(camera)>160*160 || !event.getFrustum().isVisible(batch.bounds())) continue;
            for (AntlineMeshBuilder.Dot dot : batch.dots()) {
                if (!AVAILABLE.computeIfAbsent(dot.surface(),p -> SurfacePathfinder.available(Minecraft.getInstance().level,p))) continue;
                AntlineMeshBuilder.Texture texture = connections.contains(dot.surface().position()) ? AntlineMeshBuilder.Texture.CONNECTION : dot.texture();
                VertexConsumer consumer = buffers.getBuffer(TYPES.get(texture).get(variant));
                vertex(consumer,pose,dot.a(),color); vertex(consumer,pose,dot.b(),color);
                vertex(consumer,pose,dot.c(),color); vertex(consumer,pose,dot.d(),color);
            }
        }
    }
    private static void vertex(VertexConsumer consumer, PoseStack pose, AntlineMeshBuilder.Vertex vertex, int color) {
        Vec3 p = vertex.position();
        consumer.addVertex(pose.last().pose(),(float)p.x,(float)p.y,(float)p.z).setUv(vertex.u(),vertex.v()).setColor(color);
    }
}
