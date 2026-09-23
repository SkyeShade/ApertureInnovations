package net.mistersecret312.aperture_innovations.blocks;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.mistersecret312.aperture_innovations.data.antline.graph.SurfacePoint;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.ticks.TickPriority;
import net.mistersecret312.aperture_innovations.block_entities.AntlineOutputBlockEntity;
import net.mistersecret312.aperture_innovations.init.BlockEntityInit;
import net.mistersecret312.aperture_innovations.init.ItemInit;
import net.mistersecret312.aperture_innovations.items.ColorfulGelItem;
import org.jetbrains.annotations.Nullable;

import java.awt.*;
import java.util.List;

import static net.mistersecret312.aperture_innovations.blocks.AntlineEndpointShapes.*;

public class AntlineOutputBlock extends BaseEntityBlock
{
	public static final MapCodec<AntlineOutputBlock> CODEC = simpleCodec(AntlineOutputBlock::new);

	public static final DirectionProperty NORMAL = DirectionProperty.create("normal");
	public static final DirectionProperty FACING = DirectionProperty.create("facing");
	public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
	// Defaults retain the centers of old saved checkmarks. New placement uses the shared dot grid.
	public static final IntegerProperty GRID_U = IntegerProperty.create("grid_u",0,4);
	public static final IntegerProperty GRID_V = IntegerProperty.create("grid_v",0,4);
	public static int gridCoordinate(int slot) { return slot == 0 ? 8 : slot*4-2; }
	private static int gridSlot(int coordinate) { return coordinate == 8 ? 0 : (coordinate+2)/4; }

	public AntlineOutputBlock(Properties properties)
	{
		super(properties);
		this.registerDefaultState(this.defaultBlockState()
									  .setValue(NORMAL, Direction.NORTH)
									  .setValue(FACING, Direction.UP)
									  .setValue(ACTIVE, false).setValue(GRID_U,0).setValue(GRID_V,0));
	}

	@Override
	public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> components,
								TooltipFlag tooltipFlag)
	{
		super.appendHoverText(stack, context, components, tooltipFlag);
		components.add(Component.translatable("tooltip.aperture_innovations.antline_checkmark").withStyle(ChatFormatting.DARK_PURPLE));

		Level level = context.level();
		if(level != null)
		{
			Color hsbColor = Color.getHSBColor(level.getTimeOfDay(1f)*50, 1f, 1f);
			components.add(Component.translatable("tooltip.aperture_innovations.is_colorable").withStyle((style -> style.withColor(
					hsbColor.getRGB()))));
		}
	}

	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
											  Player player, InteractionHand hand, BlockHitResult hitResult)
	{
		if(stack.is(ItemInit.COLORFUL_GEL))
		{
			ColorfulGelItem gel = (ColorfulGelItem) stack.getItem();
			int color = gel.getColor(stack);

			AntlineOutputBlockEntity antline = (AntlineOutputBlockEntity) level.getBlockEntity(pos);
			if(antline == null)
				return ItemInteractionResult.FAIL;

			if(player.isCrouching())
				antline.activeColor = color;
			else antline.color = color;
			antline.defaultColors = false;
			antline.setChanged();
			level.sendBlockUpdated(pos, state, state, 3);

			return ItemInteractionResult.sidedSuccess(level.isClientSide());
		}

		return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
	}

	@Override
	protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
									 LevelAccessor level, BlockPos pos, BlockPos neighborPos)
	{
		if(!canSurvive(state, level, pos))
		{
			return Blocks.AIR.defaultBlockState();
		}

		return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
	}

	@Override
	public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		BlockPos blockpos = pos.relative(state.getValue(NORMAL).getOpposite());
		BlockState blockstate = level.getBlockState(blockpos);
		return this.canSurviveOn(level, blockpos, blockstate, state.getValue(NORMAL));
	}

	private boolean canSurviveOn(BlockGetter level, BlockPos pos, BlockState state, Direction direction) {
		return state.isFaceSturdy(level, pos, direction);
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation)
	{
		SurfacePoint point = componentPoint(state);
		var rotated = rotatePoint(point,rotation);
		state = state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
		return state.setValue(NORMAL, rotated.face()).setValue(GRID_U,gridSlot(rotated.u())).setValue(GRID_V,gridSlot(rotated.v()));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror)
	{
		SurfacePoint point = componentPoint(state);
		var p = point.position();
		var transformed = new net.minecraft.world.phys.Vec3(mirror == Mirror.FRONT_BACK ? 1-p.x : p.x,p.y,mirror == Mirror.LEFT_RIGHT ? 1-p.z : p.z);
		Direction normal = mirror.mirror(point.face());
		SurfacePoint next = coordinates(normal,transformed);
		return state.setValue(NORMAL,normal).setValue(FACING,mirror.mirror(state.getValue(FACING))).setValue(GRID_U,gridSlot(next.u())).setValue(GRID_V,gridSlot(next.v()));
	}

	private static SurfacePoint componentPoint(BlockState state) { return new SurfacePoint(BlockPos.ZERO,state.getValue(NORMAL),gridCoordinate(state.getValue(GRID_U)),gridCoordinate(state.getValue(GRID_V))); }
	private static SurfacePoint coordinates(Direction face, net.minecraft.world.phys.Vec3 p) {
		return new SurfacePoint(BlockPos.ZERO,face,(int)Math.round((face.getAxis()==Direction.Axis.X ? p.z : p.x)*16),(int)Math.round((face.getAxis()==Direction.Axis.Y ? p.z : p.y)*16));
	}
	private static SurfacePoint rotatePoint(SurfacePoint point, Rotation rotation) {
		var p = point.position();
		var transformed = switch (rotation) {
			case NONE -> p;
			case CLOCKWISE_90 -> new net.minecraft.world.phys.Vec3(1-p.z,p.y,p.x);
			case CLOCKWISE_180 -> new net.minecraft.world.phys.Vec3(1-p.x,p.y,1-p.z);
			case COUNTERCLOCKWISE_90 -> new net.minecraft.world.phys.Vec3(p.z,p.y,1-p.x);
		};
		return coordinates(rotation.rotate(point.face()),transformed);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context)
	{
		Direction normal = state.getValue(NORMAL);

		if (state.getValue(GRID_U) != 0 || state.getValue(GRID_V) != 0) {
			SurfacePoint point = componentPoint(state);
			var center = point.position().subtract(net.minecraft.world.phys.Vec3.atLowerCornerOf(normal.getNormal()).scale(.96875));
			double x = normal.getAxis()==Direction.Axis.X ? .03125 : .125;
			double y = normal.getAxis()==Direction.Axis.Y ? .03125 : .125;
			double z = normal.getAxis()==Direction.Axis.Z ? .03125 : .125;
			return net.minecraft.world.phys.shapes.Shapes.box(center.x-x,center.y-y,center.z-z,center.x+x,center.y+y,center.z+z);
		}

		return switch (normal)
		{
			case UP -> SHAPE_UP;
			case DOWN -> SHAPE_DOWN;
			case NORTH -> SHAPE_NORTH;
			case SOUTH -> SHAPE_SOUTH;
			case EAST -> SHAPE_EAST;
			case WEST -> SHAPE_WEST;
		};
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context)
	{
		BlockState state = this.defaultBlockState();
		Direction direction = context.getClickedFace().getAxis().isHorizontal() ?
									  context.getNearestLookingVerticalDirection()
									  : context.getHorizontalDirection();

		state = state.setValue(NORMAL, context.getClickedFace());
		state = state.setValue(FACING, direction);
		SurfacePoint point = SurfacePoint.at(context.getClickedPos().relative(context.getClickedFace().getOpposite()),context.getClickedFace(),context.getClickLocation());
		state = state.setValue(GRID_U,gridSlot(point.u())).setValue(GRID_V,gridSlot(point.v()));
		return state;
	}

	@Override
	protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction)
	{
		BlockEntity blockEntity = level.getBlockEntity(pos);
		if(blockEntity instanceof AntlineOutputBlockEntity output)
		{
			if(state.getValue(ACTIVE) && direction.equals(state.getValue(NORMAL)))
				return output.signal;
		}
		return 0;
	}

	@Override
	protected boolean isSignalSource(BlockState state) { return true; }

	@Override
	protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
		return level.getBlockEntity(pos) instanceof AntlineOutputBlockEntity output ? output.signal : 0;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder)
	{
		builder.add(NORMAL, FACING, ACTIVE, GRID_U, GRID_V);
		super.createBlockStateDefinition(builder);
	}

	@Override
	protected RenderShape getRenderShape(BlockState state)
	{
		return RenderShape.ENTITYBLOCK_ANIMATED;
	}

	@Override
	protected MapCodec<? extends BaseEntityBlock> codec()
	{
		return CODEC;
	}

	@Override
	public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state)
	{
		return BlockEntityInit.CHECKMARK.get().create(pos, state);
	}
}
