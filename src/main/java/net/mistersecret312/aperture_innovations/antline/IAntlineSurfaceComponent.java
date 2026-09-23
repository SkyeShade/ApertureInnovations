package net.mistersecret312.aperture_innovations.antline;

import net.minecraft.core.*;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;

/** Physical components expose the same supporting face and grid address as graph nodes. */
public interface IAntlineSurfaceComponent extends IAntlineConnectable {
    Direction getNormal();
    Direction getFacing();
    default int gridU() { return 8; }
    default int gridV() { return 8; }
    default SurfaceGrid.Footprint surfaceFootprint(BlockPos pos) {
        var center=new SurfacePoint(pos.relative(getNormal().getOpposite()),getNormal(),gridU(),gridV());
        return SurfaceGrid.nearest(center.support(),center.face(),center.position(),gridU()==8 && gridV()==8 ? 2 : 1);
    }
    @Override default java.util.List<SurfacePoint> antlineAttachments(BlockPos pos,String port) {
        return surfaceFootprint(pos).points();
    }
    @Override default SurfacePoint antlinePoint(BlockPos pos, Direction face, Vec3 hit) {
        return IAntlineConnectable.nearestAttachment(antlineAttachments(pos,"signal"),hit);
    }
}
