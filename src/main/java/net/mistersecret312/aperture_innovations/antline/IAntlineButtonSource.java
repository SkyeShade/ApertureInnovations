package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.blocks.multiblock.OrientedMasterBlock;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;

/** Button bases attach on their mounting plane; all physical cells share the native signal output. */
public interface IAntlineButtonSource extends IAntlineConnectable {
    BlockPos getBlockPos();
    BlockState getBlockState();
    Level getLevel();

    @Override default List<Port> antlinePorts() {
        return List.of(new Port("signal",true,false,getBlockState().getValue(OrientedMasterBlock.NORMAL)));
    }
    @Override default List<SurfacePoint> antlineAttachments(BlockPos pos,String port) {
        if(!port.equals("signal") || getLevel()==null) return List.of();
        var state=getBlockState();
        var normal=state.getValue(OrientedMasterBlock.NORMAL);
        var shape=((OrientedMasterBlock)state.getBlock()).getFullShape(getLevel(),pos,state);
        if(shape.isEmpty()) return List.of();
        var bounds=shape.bounds().move(pos);
        var base=new SurfacePoint(pos.relative(normal.getOpposite()),normal,2,2);
        var min=SurfacePoint.project(base.support(),normal,new Vec3(bounds.minX,bounds.minY,bounds.minZ));
        var max=SurfacePoint.project(base.support(),normal,new Vec3(bounds.maxX,bounds.maxY,bounds.maxZ));
        List<SurfacePoint> points=new ArrayList<>();
        // Geometry must not depend on loaded dummy blocks: their transient rebuild must not move saved wires.
        // Only cells beneath the actual base, including multiblock dummy sections.
        for(int v=(int)Math.floor(min.v());v<=Math.floor(max.v());v++)
            for(int u=(int)Math.floor(min.u());u<=Math.floor(max.u());u++) {
                var support=base.support().relative(base.uAxis(),u).relative(base.vAxis(),v);
                for(var point:SurfaceGrid.square(support,normal,0,0,4).points()) {
                    var uv=SurfacePoint.project(base.support(),normal,point.position());
                    if(uv.u()>=min.u() && uv.u()<=max.u() && uv.v()>=min.v() && uv.v()<=max.v())
                        points.add(point);
                }
            }
        return List.copyOf(points);
    }
    @Override default SurfacePoint antlinePoint(BlockPos pos,Direction face,Vec3 hit) {
        var point=IAntlineConnectable.nearestAttachment(antlineAttachments(pos,"signal"),hit);
        return point==null ? SurfacePoint.at(pos,face,hit) : point;
    }
    @Override default int sampleAntline(String port) {
        if(!port.equals("signal") || getLevel()==null) return 0;
        return getBlockState().getSignal(getLevel(),getBlockPos(),getBlockState().getValue(OrientedMasterBlock.NORMAL))>0 ? 15 : 0;
    }
    @Override default void acceptAntline(String port,int strength) { /* A button is a source only. */ }
}
