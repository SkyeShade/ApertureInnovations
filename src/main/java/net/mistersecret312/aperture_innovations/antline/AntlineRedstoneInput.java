package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.level.Level;
import net.mistersecret312.aperture_innovations.data.antline.graph.SurfacePoint;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Samples native power through a view that contains no virtual Antline signals. */
public final class AntlineRedstoneInput {
    private record Query(BlockPos pos, Direction direction, boolean strong) {}
    private final Level level;
    private final AntlineWorldAccess world;
    public AntlineRedstoneInput(Level level) { this.level=level; world=new AntlineWorldAccess(level); }
    public int at(SurfacePoint point) {
        return Math.max(contact(point.support()),emitter(point.support().relative(point.face())));
    }

    public int contact(BlockPos support) {
        for (Direction direction:Direction.values()) {
            if (signal(support,direction,false,new HashSet<>(),0)>0
                    || signal(support.relative(direction),direction,false,new HashSet<>(),0)>0) return 15;
        }
        return 0;
    }
    public int emitter(BlockPos pos) {
        for(Direction direction:Direction.values()) if(signal(pos,direction,false,new HashSet<>(),0)>0) return 15;
        return 0;
    }
    private int signal(BlockPos pos, Direction direction, boolean strong, Set<Query> visited, int depth) {
        if (depth>64 || !level.hasChunkAt(pos) || !visited.add(new Query(pos,direction,strong))) return 0;
        // Component outputs enter through named graph ports, never through a second implicit contact.
        if(world.getBlockEntity(pos) instanceof IAntlineConnectable) return 0;
        var state=world.getBlockState(pos);
        int nativeSignal=strong ? state.getDirectSignal(world,pos,direction) : state.getSignal(world,pos,direction);
        if(state.getBlock() instanceof RedStoneWireBlock) {
            if(nativeSignal==0) return 0;
            // Dust stores its power in block state. Prove an external driver exists instead of
            // accepting yesterday's Antline-powered dust as a new source and latching the network.
            for(Direction side:Direction.values()) {
                BlockPos adjacent=pos.relative(side);
                if(signal(adjacent,side,false,visited,depth+1)>0) return 15;
                if(side.getAxis().isHorizontal()) for(int dy:new int[]{-1,1}) {
                    BlockPos step=adjacent.offset(0,dy,0);
                    if(world.getBlockState(step).getBlock() instanceof RedStoneWireBlock && signal(step,side,false,visited,depth+1)>0) return 15;
                }
            }
            return 0;
        }
        if(state.getBlock() instanceof DiodeBlock) {
            if(nativeSignal==0) return 0;
            if(state.hasProperty(BlockStateProperties.LOCKED) && state.getValue(BlockStateProperties.LOCKED)) return 15;
            Direction rear=state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            BlockPos input=pos.relative(rear);
            if(state.getBlock() instanceof ComparatorBlock && world.getBlockState(input).hasAnalogOutputSignal()
                    && world.getBlockState(input).getAnalogOutputSignal(level,input)>0) return 15;
            return signal(input,rear,false,visited,depth+1)>0 ? 15 : 0;
        }
        if(nativeSignal>0) return 15;
        if(!strong && state.isRedstoneConductor(world,pos)) {
            for(Direction side:Direction.values()) if(signal(pos.relative(side),side,true,visited,depth+1)>0) return 15;
        }
        return 0;
    }
}
