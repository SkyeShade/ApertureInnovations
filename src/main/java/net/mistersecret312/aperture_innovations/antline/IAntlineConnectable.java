package net.mistersecret312.aperture_innovations.antline;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.data.antline.graph.SurfacePoint;

/** Device contract independent of saved graph structure. Inputs are delivered only after settling. */
public interface IAntlineConnectable
{
    record Port(String name, boolean source, boolean sink, Direction face) {
        public Port(String name, boolean source, boolean sink) { this(name,source,sink,null); }
        public boolean acceptsFace(Direction side) { return face == null || face == side; }
    }
    default List<Port> antlinePorts() { return List.of(new Port("signal", true, true)); }
    default List<Port> antlinePortsAt(BlockPos pos, SurfacePoint point) {
        return antlinePorts().stream().filter(port -> {
            var attachments=antlineAttachments(pos,port.name());
            return attachments.isEmpty() || attachments.contains(point);
        }).toList();
    }
    default SurfacePoint antlinePoint(BlockPos pos, Direction face, Vec3 hit) { return SurfacePoint.at(pos,face,hit); }
    /** Physical locations are separate from the named logical port and its shared state. */
    default List<SurfacePoint> antlineAttachments(BlockPos pos,String port) { return List.of(); }
    /** Retain a valid selected cell; only legacy or moved attachments need snapping. */
    default SurfacePoint antlineAnchor(BlockPos pos,String port,SurfacePoint previous) {
        return nearestAttachment(antlineAttachments(pos,port),previous.position());
    }
    static SurfacePoint nearestAttachment(List<SurfacePoint> attachments,Vec3 hit) {
        return attachments.stream().min(java.util.Comparator.comparingDouble(p -> p.position().distanceToSqr(hit))).orElse(null);
    }
    default int sampleAntline(String port) { return 0; }
    void acceptAntline(String port, int strength);
}
