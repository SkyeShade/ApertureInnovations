package net.mistersecret312.aperture_innovations.blocks;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.mistersecret312.aperture_innovations.block_entities.AntlineSurfaceBlockEntity;
import net.mistersecret312.aperture_innovations.init.BlockEntityInit;

/** Geometry and vanilla output are derived from the entries, never a single face property. */
public final class AntlineSurfaceBlock extends BaseEntityBlock {
    public static final MapCodec<AntlineSurfaceBlock> CODEC = simpleCodec(AntlineSurfaceBlock::new);
    public AntlineSurfaceBlock(Properties properties) { super(properties); }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new AntlineSurfaceBlockEntity(pos,state); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape shape = Shapes.empty();
        if (level.getBlockEntity(pos) instanceof AntlineSurfaceBlockEntity holder) {
            if (context instanceof EntityCollisionContext entityContext && entityContext.getEntity() instanceof Player player) {
                var eye=player.getEyePosition();
                var selected=holder.hit(eye,eye.add(player.getLookAngle().scale(player.blockInteractionRange()+.03)));
                if (selected!=null) return Shapes.create(selected.bounds().move(-pos.getX(),-pos.getY(),-pos.getZ()));
            }
            for (var component : holder.surfaceComponents()) shape = Shapes.or(shape,Shapes.create(component.bounds().move(-pos.getX(),-pos.getY(),-pos.getZ())));
        }
        return shape;
    }
    @Override protected boolean isSignalSource(BlockState state) { return true; }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof AntlineSurfaceBlockEntity holder)) return InteractionResult.PASS;
        var eye = player.getEyePosition();
        var component = holder.hit(eye,eye.add(player.getLookAngle().scale(player.blockInteractionRange()+.03)));
        if (component == null || component.kind != net.mistersecret312.aperture_innovations.antline.AntlineSurfaceComponent.Kind.TIMER) return InteractionResult.PASS;
        if (!level.isClientSide()) {
            component.duration = Math.clamp(component.duration+(player.isShiftKeyDown() ? -5 : 5),1,72000);
            holder.changed();
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("Timer: "+component.duration/20f+" seconds"),true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.getItem() instanceof net.mistersecret312.aperture_innovations.items.AntlineSurfaceItem
                || stack.getItem() instanceof net.mistersecret312.aperture_innovations.items.MultiToolItem)
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if (!(stack.getItem() instanceof net.mistersecret312.aperture_innovations.items.ColorfulGelItem gel)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!(level.getBlockEntity(pos) instanceof AntlineSurfaceBlockEntity holder)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var eye = player.getEyePosition();
        var component = holder.hit(eye,eye.add(player.getLookAngle().scale(player.blockInteractionRange()+.03)));
        if (component == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide()) {
            if (player.isShiftKeyDown()) component.activeColor = gel.getColor(stack); else component.idleColor = gel.getColor(stack);
            component.defaultColors = false; holder.changed();
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }
    @Override protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof AntlineSurfaceBlockEntity holder ? holder.output(direction) : 0;
    }
    @Override protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof AntlineSurfaceBlockEntity holder ? holder.output(direction) : 0;
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type,BlockEntityInit.ANTLINE_SURFACE.get(),AntlineSurfaceBlockEntity::tick);
    }
}
