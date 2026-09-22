package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.blocks.*;
import net.mistersecret312.aperture_innovations.blocks.multiblock.DummyBlock;
import net.mistersecret312.aperture_innovations.block_entities.VitalApparatusVentBlockEntity;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;

public final class AntlineEndpointResolver
{
    public static IAntlineConnectable resolve(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return null;
        if (level.getBlockEntity(pos) instanceof IAntlineConnectable endpoint) return endpoint;
        if (level.getBlockEntity(pos) instanceof VitalApparatusVentBlockEntity vent) return new IAntlineConnectable() {
            public List<Port> antlinePorts() { return List.of(new Port("signal",false,true)); }
            public void acceptAntline(String port, int strength) { vent.toggleHatch(strength > 0); if (strength > 0) vent.fizzleTrackedEntity(level); }
        };
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof LargeButtonBlock || state.getBlock() instanceof PedestalButtonBlock) return new IAntlineConnectable() {
            public List<Port> antlinePorts() { return List.of(new Port("signal",true,false)); }
            public int sampleAntline(String port) { return state.getValue(LargeButtonBlock.PRESSED) ? 15 : 0; }
            public void acceptAntline(String port, int strength) { }
        };
        if (level.getBlockState(pos).getBlock() instanceof DummyBlock dummy) {
            BlockPos masterPos = dummy.getMasterPos(level,pos);
            if (masterPos == null || !level.hasChunkAt(masterPos)) return null;
            if (!(level.getBlockState(masterPos).getBlock() instanceof DummyBlock)) return resolve(level,masterPos);
        }
        return null;
    }
    public static boolean available(ServerLevel level, AntlineEndpointRef ref) {
        return ref.dimension().equals(level.dimension().location()) && level.hasChunkAt(ref.position())
                && (resolve(level,ref.position()) != null || level.getBlockState(ref.position()).isSignalSource());
    }
    public static int sample(ServerLevel level, AntlineEndpointRef ref) {
        if (!available(level,ref)) return 0;
        IAntlineConnectable endpoint = resolve(level,ref.position());
        if (endpoint != null) return endpoint.antlinePorts().stream().anyMatch(p -> p.name().equals(ref.port()) && p.source()) ? Math.clamp(endpoint.sampleAntline(ref.port()),0,15) : 0;
        BlockState state = level.getBlockState(ref.position());
        // Sample only the addressed source. Sampling surrounding power would feed physical sink output back into itself.
        if (!state.isSignalSource()) return 0;
        for (Direction d : Direction.values()) if (!level.hasChunkAt(ref.position().relative(d))) return 0;
        int strength = 0;
        for (Direction d : Direction.values()) strength = Math.max(strength,state.getSignal(level,ref.position(),d));
        return strength;
    }
    public static void apply(ServerLevel level, AntlineEndpointRef ref, int strength) {
        if (!available(level,ref)) return;
        IAntlineConnectable endpoint = resolve(level,ref.position());
        if (endpoint != null && endpoint.antlinePorts().stream().anyMatch(p -> p.name().equals(ref.port()) && p.sink())) endpoint.acceptAntline(ref.port(),strength);
    }
    public static SurfacePoint point(Level level, BlockPos pos, Direction face, Vec3 hit) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof DummyBlock dummy) {
            BlockPos master = dummy.getMasterPos(level,pos);
            if (master != null && level.hasChunkAt(master)) { pos = master; state = level.getBlockState(pos); }
        }
        if (state.hasProperty(AntlineOutputBlock.NORMAL) && (resolve(level,pos) != null || state.isSignalSource())) {
            Direction normal = state.getValue(AntlineOutputBlock.NORMAL);
            return new SurfacePoint(pos.relative(normal.getOpposite()),normal,8,8);
        }
        if (state.isSignalSource() && !state.isFaceSturdy(level,pos,face)) {
            Direction normal = Direction.UP;
            if (state.hasProperty(BlockStateProperties.ATTACH_FACE)) {
                normal = switch (state.getValue(BlockStateProperties.ATTACH_FACE)) {
                    case FLOOR -> Direction.UP;
                    case CEILING -> Direction.DOWN;
                    case WALL -> state.getValue(BlockStateProperties.HORIZONTAL_FACING);
                };
            }
            return new SurfacePoint(pos.relative(normal.getOpposite()),normal,8,8);
        }
        return SurfacePoint.at(pos,face,hit);
    }
    public static AntlineEndpointRef reference(Level level, SurfacePoint p) {
        for (BlockPos address : List.of(p.support().relative(p.face()),p.support())) {
            BlockPos pos = address;
            if (!level.hasChunkAt(pos)) continue;
            if (level.getBlockState(pos).getBlock() instanceof DummyBlock dummy) {
                BlockPos master = dummy.getMasterPos(level,pos);
                if (master == null || !level.hasChunkAt(master)) continue;
                pos = master;
            }
            if (resolve(level,pos) != null || level.getBlockState(pos).isSignalSource())
                return new AntlineEndpointRef(level.dimension().location(),pos,p.face(),"signal");
        }
        return null;
    }
}
