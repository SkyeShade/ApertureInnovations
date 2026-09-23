package net.mistersecret312.aperture_innovations.block_entities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.mistersecret312.aperture_innovations.antline.AntlineEndpointState;
import net.mistersecret312.aperture_innovations.antline.AntlineConfigurationProperties;
import net.mistersecret312.aperture_innovations.antline.IAntlineConnectable;
import net.mistersecret312.aperture_innovations.antline.IAntlineSurfaceComponent;
import net.mistersecret312.aperture_innovations.blocks.AntlineOutputBlock;
import net.mistersecret312.aperture_innovations.init.BlockEntityInit;
import net.mistersecret312.aperture_innovations.network.ClientboundAntlineOutputUpdatePacket;
import net.mistersecret312.aperture_innovations.network.ClientboundAntlineUpdatePacket;
import net.mistersecret312.aperture_innovations.multitool.ConfigurationProperty;
import net.mistersecret312.aperture_innovations.multitool.IHaveConfiguration;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

public class AntlineOutputBlockEntity extends BlockEntity implements IAntlineSurfaceComponent, IHaveConfiguration
{
	@Override public int gridU() { return AntlineOutputBlock.gridCoordinate(getBlockState().getValue(AntlineOutputBlock.GRID_U)); }
	@Override public int gridV() { return AntlineOutputBlock.gridCoordinate(getBlockState().getValue(AntlineOutputBlock.GRID_V)); }
	public boolean toggleMode, latched, previousInput;
	public boolean defaultColors = true;

	@Override public void acceptAntline(String port, int strength) {
		if (level == null || level.isClientSide()) return;
		var state = new AntlineEndpointState.Checkmark(latched,previousInput,signal);
		var updated = state.accept(strength,toggleMode);
		boolean changed = !state.equals(updated);
		previousInput = updated.previousInput(); latched = updated.latched(); signal = updated.output();
		if (changed) {
			level.setBlock(worldPosition,getBlockState().setValue(AntlineOutputBlock.ACTIVE,signal > 0),3);
			level.updateNeighborsAt(worldPosition,getBlockState().getBlock());
			level.updateNeighborsAt(worldPosition.relative(getNormal().getOpposite()),getBlockState().getBlock());
			setChanged();
		}
	}
	@Override public int sampleAntline(String port) { return signal; }
	@Override public List<ConfigurationProperty<?>> getConfigurationProperties(RegistryAccess access) {
		return List.of(
			AntlineConfigurationProperties.toggle("default_colors",v -> defaultColors=v,() -> defaultColors),
			AntlineConfigurationProperties.toggle("toggle_mode",v -> toggleMode=v,() -> toggleMode),
			AntlineConfigurationProperties.color("idle_color",v -> color=v,() -> color),
			AntlineConfigurationProperties.color("active_color",v -> activeColor=v,() -> activeColor));
	}
	public int color = -1;
	public int activeColor = -1;

	public int signal = 0;

	public AntlineOutputBlockEntity(BlockPos pos, BlockState blockState)
	{
		super(BlockEntityInit.CHECKMARK.get(), pos, blockState);
	}

	@Override
	public void setChanged()
	{
		if(getLevel() != null && !getLevel().isClientSide())
		{
			PacketDistributor.sendToPlayersTrackingChunk((ServerLevel) getLevel(), new ChunkPos(getBlockPos()),
					new ClientboundAntlineOutputUpdatePacket(getBlockPos(), color, activeColor));
		}
		super.setChanged();
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket()
	{
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries)
	{
		return this.saveWithoutMetadata(registries);
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries)
	{

		tag.putInt("color", this.color);
		tag.putInt("active_color", this.activeColor);

		tag.putInt("signal", this.signal);
		tag.putBoolean("toggle_mode",toggleMode); tag.putBoolean("latched",latched); tag.putBoolean("previous_input",previousInput);
		tag.putBoolean("default_colors",defaultColors);

		super.saveAdditional(tag, registries);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries)
	{
		super.loadAdditional(tag, registries);

		this.color = tag.getInt("color");
		this.activeColor = tag.getInt("active_color");

		this.signal = tag.getInt("signal");
		toggleMode = tag.getBoolean("toggle_mode"); latched = tag.getBoolean("latched"); previousInput = tag.getBoolean("previous_input");
		defaultColors = tag.contains("default_colors") ? tag.getBoolean("default_colors") : color == -1 && activeColor == -1;
	}

	public Direction getNormal()
	{
		return getBlockState().getValue(AntlineOutputBlock.NORMAL);
	}

	public Direction getFacing()
	{
		return getBlockState().getValue(AntlineOutputBlock.FACING);
	}

}
