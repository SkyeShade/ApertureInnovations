package net.mistersecret312.aperture_innovations.antline;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.material.FluidState;

/** Read-only view that never creates or refreshes a chunk ticket, including indirect shape/signal queries. */
public final class AntlineWorldAccess implements SignalGetter {
    private final Level level;
    public AntlineWorldAccess(Level level) { this.level = level; }
    private ChunkAccess chunk(BlockPos pos) {
        if (!level.hasChunkAt(pos)) return null;
        return level.getChunkSource().getChunk(pos.getX()>>4,pos.getZ()>>4,ChunkStatus.FULL,false);
    }
    @Override public BlockState getBlockState(BlockPos pos) {
        ChunkAccess chunk = chunk(pos);
        return chunk == null ? Blocks.VOID_AIR.defaultBlockState() : chunk.getBlockState(pos);
    }
    @Override public BlockEntity getBlockEntity(BlockPos pos) {
        ChunkAccess chunk = chunk(pos);
        return chunk instanceof LevelChunk loaded ? loaded.getBlockEntity(pos) : null;
    }
    @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    @Override public int getHeight() { return level.getHeight(); }
    @Override public int getMinBuildHeight() { return level.getMinBuildHeight(); }
}
