package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.blocks.multiblock.DummyBlock;
import net.mistersecret312.aperture_innovations.blocks.AntlineOutputBlock;
import net.mistersecret312.aperture_innovations.block_entities.multiblock.DummyBlockEntity;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import net.mistersecret312.aperture_innovations.init.TagInit;

/** Resolves loaded device identities, then adapts vanilla redstone to the same port contract. */
public final class AntlineEndpointResolver {
    public static BlockPos canonicalPosition(Level level, BlockPos address) {
        var view = new AntlineWorldAccess(level);
        Set<BlockPos> visited = new HashSet<>();
        BlockPos pos = address;
        while (pos != null && level.hasChunkAt(pos) && visited.add(pos)) {
            if (!(view.getBlockState(pos).getBlock() instanceof DummyBlock)) return pos;
            pos = view.getBlockEntity(pos) instanceof DummyBlockEntity dummy ? dummy.getMasterPos() : null;
        }
        return null;
    }

    public static IAntlineConnectable resolve(Level level, BlockPos address) {
        var view = new AntlineWorldAccess(level);
        BlockPos pos = canonicalPosition(level,address);
        if (pos == null) return null;
        if (view.getBlockEntity(pos) instanceof IAntlineConnectable endpoint) return endpoint;
        BlockState state = view.getBlockState(pos);
        boolean source = state.isSignalSource(), sink = state.is(TagInit.Blocks.ANTLINE_RECEIVERS);
        if (!source && !sink) return null;
        return new IAntlineConnectable() {
            public List<Port> antlinePorts() { return List.of(new Port("signal",source,sink)); }
            public int sampleAntline(String port) {
                return new AntlineRedstoneInput(level).emitter(pos);
            }
            public void acceptAntline(String port, int strength) { /* Vanilla sinks use staged face signals. */ }
        };
    }

    public static IAntlineConnectable.Port port(Level level, AntlineEndpointRef ref) {
        if (!ref.dimension().equals(level.dimension().location())) return null;
        IAntlineConnectable endpoint = resolve(level,ref.position());
        return endpoint == null ? null : endpoint.antlinePorts().stream()
                .filter(p -> p.name().equals(ref.port()) && p.acceptsFace(ref.face())).findFirst().orElse(null);
    }
    public static boolean available(ServerLevel level, AntlineEndpointRef ref) { return port(level,ref) != null; }
    public static boolean supports(Level level, AntlineEndpointRef ref, AntlineNode.Port graphPort) {
        var port = port(level,ref);
        return port != null && switch (graphPort.role()) {
            case INPUT -> port.sink();
            case OUTPUT -> port.source();
            case PASSIVE -> port.source() || port.sink();
        };
    }
    public static int sample(ServerLevel level, AntlineEndpointRef ref) {
        var port = port(level,ref);
        return port != null && port.source() ? Math.clamp(resolve(level,ref.position()).sampleAntline(ref.port()),0,15) : 0;
    }
    public static void apply(ServerLevel level, AntlineEndpointRef ref, int strength) {
        var port = port(level,ref);
        if (port != null && port.sink()) resolve(level,ref.position()).acceptAntline(ref.port(),Math.clamp(strength,0,15));
    }
    public static boolean vanillaSink(Level level, AntlineEndpointRef ref) {
        var port = port(level,ref);
        BlockPos pos = canonicalPosition(level,ref.position());
        return port != null && port.sink() && pos != null && !(new AntlineWorldAccess(level).getBlockEntity(pos) instanceof IAntlineConnectable);
    }

    public static SurfacePoint gridPort(Level level,SurfacePoint point) {
        var ref=reference(level,point);
        var endpoint=ref==null ? null : resolve(level,ref.position());
        return endpoint==null ? null : endpoint.antlineAnchor(ref.position(),ref.port(),point);
    }

    public static SurfacePoint point(Level level, BlockPos address, Direction face, Vec3 hit) {
        var view = new AntlineWorldAccess(level);
        BlockPos pos = canonicalPosition(level,address);
        if (pos == null) return SurfacePoint.at(address,face,hit);
        if (view.getBlockEntity(pos) instanceof IAntlineConnectable endpoint) return endpoint.antlinePoint(pos,face,hit);
        BlockState state = view.getBlockState(pos);
        if (resolve(level,pos) != null && !state.isFaceSturdy(view,pos,face)) {
            Direction normal = Direction.UP;
            if (state.hasProperty(AntlineOutputBlock.NORMAL)) {
                normal = state.getValue(AntlineOutputBlock.NORMAL);
            } else if (state.hasProperty(BlockStateProperties.ATTACH_FACE)) {
                normal = switch (state.getValue(BlockStateProperties.ATTACH_FACE)) {
                    case FLOOR -> Direction.UP;
                    case CEILING -> Direction.DOWN;
                    case WALL -> state.getValue(BlockStateProperties.HORIZONTAL_FACING);
                };
            } else if (state.hasProperty(BlockStateProperties.FACING)) {
                normal = state.getValue(BlockStateProperties.FACING);
            }
            return SurfacePoint.at(pos.relative(normal.getOpposite()),normal,hit);
        }
        return SurfacePoint.at(pos,face,hit);
    }

    public static AntlineEndpointRef reference(Level level, SurfacePoint point) {
        var view = new AntlineWorldAccess(level);
        for (BlockPos address : List.of(point.support().relative(point.face()),point.support())) {
            BlockPos pos = canonicalPosition(level,address);
            if (pos == null) continue;
            var endpoint = resolve(level,pos);
            if (endpoint == null) continue;
            var port = endpoint.antlinePortsAt(pos,point).stream().filter(p -> p.acceptsFace(point.face()))
                    .sorted(Comparator.comparing(IAntlineConnectable.Port::name)).findFirst();
            if (port.isPresent()) {
                Direction face = point.face();
                // Diodes receive power at their rear, regardless of which exposed plate was clicked.
                if (view.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.DiodeBlock)
                    face = view.getBlockState(pos).getValue(BlockStateProperties.HORIZONTAL_FACING);
                return new AntlineEndpointRef(level.dimension().location(),pos,face,port.get().name());
            }
        }
        return null;
    }
}
