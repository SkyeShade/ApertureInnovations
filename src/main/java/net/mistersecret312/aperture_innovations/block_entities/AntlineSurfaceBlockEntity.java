package net.mistersecret312.aperture_innovations.block_entities;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.antline.*;
import net.mistersecret312.aperture_innovations.data.antline.graph.SurfacePoint;
import net.mistersecret312.aperture_innovations.init.BlockEntityInit;

/** A chunk-owned holder; removing one entry never removes its neighbors. */
public final class AntlineSurfaceBlockEntity extends BlockEntity implements IAntlineConnectable {
    private final Map<String,AntlineSurfaceComponent> components = new LinkedHashMap<>();
    private final Map<String,Integer> graphInputs = new HashMap<>();
    private int previousOutput;
    public AntlineSurfaceBlockEntity(BlockPos pos, BlockState state) { super(BlockEntityInit.ANTLINE_SURFACE.get(),pos,state); }
    public Collection<AntlineSurfaceComponent> surfaceComponents() { return Collections.unmodifiableCollection(components.values()); }
    public AntlineSurfaceComponent component(String port) { return components.get(port); }
    public AntlineSurfaceComponent at(SurfacePoint point) {
        return components.values().stream().filter(c -> c.anchor().equals(point)).findFirst()
                .orElseGet(() -> components.values().stream().filter(c -> c.contains(point)).findFirst().orElse(null));
    }
    public AntlineSurfaceComponent hit(Vec3 eye, Vec3 end) {
        return components.values().stream().filter(c -> c.bounds().inflate(.002).clip(eye,end).isPresent())
                .min(Comparator.comparingDouble(c -> c.bounds().clip(eye,end).orElse(c.anchor().position()).distanceToSqr(eye))).orElse(null);
    }
    public boolean canAdd(AntlineSurfaceComponent component) {
        return !components.containsKey(component.port) && components.values().stream().noneMatch(c -> c.overlaps(component))
                && component.anchor().support().relative(component.anchor().face()).equals(worldPosition);
    }
    public boolean add(AntlineSurfaceComponent component) {
        if (!canAdd(component)) return false;
        components.put(component.port,component); changed(); return true;
    }
    public void configure(AntlineSurfaceComponent edited) {
        var current=component(edited.port);
        if(current==null) throw new IllegalArgumentException("Missing component");
        if(!current.footprint.origin().support().equals(edited.footprint.origin().support())
                || current.footprint.origin().face()!=edited.footprint.origin().face())
            throw new IllegalArgumentException("Move within the supporting face");
        if(components.values().stream().anyMatch(c -> c!=current && c.overlaps(edited)))
            throw new IllegalArgumentException("Occupied grid cells");
        if(level instanceof net.minecraft.server.level.ServerLevel server) {
            var graph=net.mistersecret312.aperture_innovations.data.AntlineData.get(server).graph(server);
            Map<java.util.UUID,SurfacePoint> positions=new LinkedHashMap<>();
            graph.nodes().values().stream().filter(n -> n.endpoint()!=null && n.endpoint().position().equals(worldPosition)
                    && n.endpoint().port().equals(current.port))
                    .forEach(n -> {
                        var point=current.movedAttachment(n.point(),edited);
                        if(!point.equals(n.point())) positions.put(n.id(),point);
                    });
            if(AntlineEndpointGeometry.relocate(graph,positions))
                net.mistersecret312.aperture_innovations.data.AntlineData.get(server).setDirty();
        }
        var replacement=current.relocated(edited.footprint,edited.up);
        replacement.copyConfiguration(edited);
        components.put(current.port,replacement); changed();
    }
    public AntlineSurfaceComponent remove(String port) {
        var removed = components.remove(port);
        graphInputs.remove(port);
        if (removed != null) {
            changed();
            if (components.isEmpty() && level != null) level.removeBlock(worldPosition,false);
        }
        return removed;
    }
    public void changed() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);
            notifyLoadedNeighbors(worldPosition);
            for (var component : components.values()) notifyLoadedNeighbors(component.anchor().support());
        }
    }
    private void notifyLoadedNeighbors(BlockPos source) {
        // Virtual component changes must not renew tickets across the holder's chunk boundary.
        for (Direction side : Direction.values()) {
            BlockPos neighbor=source.relative(side);
            if (level.hasChunkAt(neighbor)) level.neighborChanged(neighbor,getBlockState().getBlock(),source);
        }
    }
    @Override public List<Port> antlinePorts() { return components.values().stream().map(c -> new Port(c.port,true,true,c.anchor().face())).toList(); }
    @Override public List<Port> antlinePortsAt(BlockPos pos, SurfacePoint point) {
        var component = at(point); return component == null ? List.of() : List.of(new Port(component.port,true,true,point.face()));
    }
    @Override public List<SurfacePoint> antlineAttachments(BlockPos pos,String port) {
        var component=component(port); return component==null ? List.of() : component.attachments();
    }
    @Override public SurfacePoint antlinePoint(BlockPos pos, Direction face, Vec3 hit) {
        return components.values().stream().filter(c -> c.bounds().inflate(.02).contains(hit))
                .min(Comparator.comparingDouble(c -> c.anchor().position().distanceToSqr(hit))).map(c -> c.attachment(hit))
                .orElseGet(() -> SurfacePoint.at(pos.relative(face.getOpposite()),face,hit));
    }
    @Override public int sampleAntline(String port) { var c = component(port); return c == null || level == null ? 0 : c.output(level.getGameTime()); }
    @Override public void acceptAntline(String port, int strength) {
        var c = component(port);
        if (c != null && level != null && !level.isClientSide()) {
            graphInputs.put(port,strength);
            if (c.accept(Math.max(strength,c.redstoneRole == AntlineRedstoneRole.INPUT ? new AntlineRedstoneInput(level).at(c.anchor()) : 0),level.getGameTime())) changed();
        }
    }
    public int output(Direction face) { return level == null ? 0 : components.values().stream().filter(c -> c.redstoneRole == AntlineRedstoneRole.OUTPUT && (face == null || c.anchor().face() == face)).mapToInt(c -> c.output(level.getGameTime()) > 0 ? 15 : 0).max().orElse(0); }
    public static void tick(Level level, BlockPos pos, BlockState state, AntlineSurfaceBlockEntity holder) {
        if (level.isClientSide()) return;
        boolean changed = false;
        var vanilla = new AntlineRedstoneInput(level);
        for (var c : new ArrayList<>(holder.components.values())) {
            if (level.hasChunkAt(c.anchor().support()) && !level.getBlockState(c.anchor().support()).isFaceSturdy(level,c.anchor().support(),c.anchor().face())) {
                holder.remove(c.port); changed = true;
            } else {
                changed |= c.accept(Math.max(holder.graphInputs.getOrDefault(c.port,0),c.redstoneRole == AntlineRedstoneRole.INPUT ? vanilla.at(c.anchor()) : 0),level.getGameTime());
                boolean wasRunning=c.running();
                changed |= c.tick(level.getGameTime());
                if (wasRunning && !c.running()) level.playSound(null,pos,net.mistersecret312.aperture_innovations.init.SoundInit.PEDESTAL_BUTTON_UP.get(),net.minecraft.sounds.SoundSource.BLOCKS,.25f,1);
                else if (c.tickSound(level.getGameTime())) level.playSound(null,pos,net.mistersecret312.aperture_innovations.init.SoundInit.TIMER_TICK.get(),net.minecraft.sounds.SoundSource.BLOCKS,.25f,1);
            }
        }
        int output = holder.output(null);
        if (changed || holder.previousOutput != output) { holder.previousOutput = output; holder.changed(); }
    }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag,registries);
        ListTag entries = new ListTag();
        components.values().forEach(c -> { CompoundTag entry=c.save(); entry.putInt("graph_input",graphInputs.getOrDefault(c.port,0)); entries.add(entry); });
        tag.put("surface_components",entries);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag,registries); components.clear(); graphInputs.clear();
        var entries=tag.getList("surface_components",Tag.TAG_COMPOUND);
        for (Tag entry : entries) {
            var component = AntlineSurfaceComponent.load((CompoundTag)entry);
            components.put(component.port,component);
            graphInputs.put(component.port,Math.clamp(((CompoundTag)entry).getInt("graph_input"),0,15));
        }
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
