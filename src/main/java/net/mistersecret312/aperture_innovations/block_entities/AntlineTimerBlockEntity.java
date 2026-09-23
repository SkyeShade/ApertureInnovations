package net.mistersecret312.aperture_innovations.block_entities;

import java.util.List;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.mistersecret312.aperture_innovations.antline.*;
import net.mistersecret312.aperture_innovations.blocks.AntlineTimerBlock;
import net.mistersecret312.aperture_innovations.init.*;
import net.mistersecret312.aperture_innovations.multitool.*;

public class AntlineTimerBlockEntity extends BlockEntity implements IAntlineSurfaceComponent, IHaveConfiguration
{
    public int color = -1, activeColor = -1, signal;
    public int maxTime = 160, time = 160, soundTime = 20;
    public boolean retrigger = true, analog, defaultColors = true;
    private AntlineEndpointState.Timer timing = new AntlineEndpointState.Timer(0,0,0,false,false);
    private int lastOutput;
    private boolean legacyTiming;

    public AntlineTimerBlockEntity(BlockPos pos, BlockState state) { super(BlockEntityInit.TIMER.get(),pos,state); }
    @Override public int sampleAntline(String port) { return outputStrength(); }
    @Override public void acceptAntline(String port, int strength) {
        if (level == null || level.isClientSide()) return;
        var previous = timing;
        timing = timing.accept(strength,level.getGameTime(),maxTime,retrigger);
        signal = timing.captured();
        if (!previous.equals(timing)) {
            level.setBlock(worldPosition,getBlockState().setValue(AntlineTimerBlock.ACTIVE,timing.running()),3);
            synchronize(); notifyOutput();
        }
    }
    public float remaining(float partialTick) {
        return timing.running() && level != null ? timing.remaining(level.getGameTime(),partialTick) : maxTime;
    }
    public int visualDuration() { return timing.running() ? timing.duration() : maxTime; }
    public int outputStrength() { return level == null ? 0 : timing.output(level.getGameTime(),analog); }
    private void synchronize() { setChanged(); level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3); }
    private void notifyOutput() {
        lastOutput = outputStrength();
        level.updateNeighborsAt(worldPosition,getBlockState().getBlock());
        level.updateNeighborsAt(worldPosition.relative(getNormal().getOpposite()),getBlockState().getBlock());
    }
    @Override public List<ConfigurationProperty<?>> getConfigurationProperties(RegistryAccess access) {
        return List.of(
                AntlineConfigurationProperties.integer("duration_ticks",v -> maxTime=Math.clamp(v,1,72000),() -> maxTime),
                AntlineConfigurationProperties.toggle("retrigger",v -> retrigger=v,() -> retrigger),
                AntlineConfigurationProperties.toggle("analog",v -> analog=v,() -> analog),
                AntlineConfigurationProperties.toggle("default_colors",v -> defaultColors=v,() -> defaultColors),
                AntlineConfigurationProperties.color("idle_color",v -> color=v,() -> color),
                AntlineConfigurationProperties.color("active_color",v -> activeColor=v,() -> activeColor));
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag,registries);
        tag.putInt("color",color); tag.putInt("active_color",activeColor); tag.putInt("signal",signal);
        tag.putInt("max_time",maxTime); tag.putInt("time",time); tag.putInt("sound_time",soundTime);
        tag.putLong("started",timing.started()); tag.putLong("deadline",timing.deadline());
        tag.putBoolean("running",timing.running()); tag.putBoolean("previous_input",timing.previousInput());
        tag.putBoolean("retrigger",retrigger); tag.putBoolean("analog",analog); tag.putBoolean("default_colors",defaultColors);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag,registries);
        color=tag.getInt("color"); activeColor=tag.getInt("active_color"); signal=Math.clamp(tag.getInt("signal"),0,15);
        maxTime=Math.clamp(tag.getInt("max_time"),1,72000); time=tag.getInt("time"); soundTime=tag.getInt("sound_time");
        legacyTiming=!tag.contains("running") && isActive();
        timing=new AntlineEndpointState.Timer(tag.getLong("started"),tag.getLong("deadline"),signal,
                legacyTiming || tag.getBoolean("running"),tag.getBoolean("previous_input"));
        retrigger=!tag.contains("retrigger") || tag.getBoolean("retrigger");
        analog=!tag.contains("analog") || tag.getBoolean("analog");
        defaultColors=tag.contains("default_colors") ? tag.getBoolean("default_colors") : color==-1 && activeColor==-1;
    }
    public static void tick(Level level, BlockPos pos, BlockState state, AntlineTimerBlockEntity timer) {
        if (level.isClientSide() || !timer.timing.running()) return;
        long now=level.getGameTime();
        if (timer.legacyTiming) {
            timer.legacyTiming=false;
            timer.timing=new AntlineEndpointState.Timer(now,now+Math.max(1,timer.time),timer.signal,true,false);
            timer.synchronize();
        }
        timer.time=(int)timer.remaining(0);
        var previous=timer.timing; timer.timing=timer.timing.tick(now);
        if (!timer.timing.equals(previous)) {
            timer.signal=0; timer.time=timer.maxTime;
            level.setBlock(pos,state.setValue(AntlineTimerBlock.ACTIVE,false),3);
            level.playSound(null,pos,SoundInit.PEDESTAL_BUTTON_UP.get(),SoundSource.BLOCKS,.25f,1f);
            timer.synchronize(); timer.notifyOutput();
        } else {
            if ((now-timer.timing.started())%20==0) level.playSound(null,pos,SoundInit.TIMER_TICK.get(),SoundSource.BLOCKS,.25f,1f);
            if (timer.lastOutput!=timer.outputStrength()) timer.notifyOutput();
        }
    }
    public boolean isActive() { return getBlockState().getValue(AntlineTimerBlock.ACTIVE); }
    public Direction getNormal() { return getBlockState().getValue(AntlineTimerBlock.NORMAL); }
    public Direction getFacing() { return getBlockState().getValue(AntlineTimerBlock.FACING); }
}
