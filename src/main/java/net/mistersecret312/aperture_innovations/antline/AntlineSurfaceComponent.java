package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.*;
import net.mistersecret312.aperture_innovations.data.antline.graph.SurfacePoint;
import net.mistersecret312.aperture_innovations.data.antline.graph.SurfaceGrid;
import net.mistersecret312.aperture_innovations.multitool.*;

/** One independently addressed component. Coordinates are world grid anchors, not holder slots. */
public final class AntlineSurfaceComponent implements IHaveConfiguration {
    public static Direction placementUp(Direction normal, Direction playerFacing) {
        return switch (normal) { case UP -> playerFacing; case DOWN -> playerFacing.getOpposite(); default -> Direction.UP; };
    }
    /** Old wall states recorded the player's vertical look direction, not the texture's top. */
    public static Direction legacyUp(Direction normal, Direction facing) {
        if (normal.getAxis().isHorizontal() && facing.getAxis().isVertical()) return Direction.UP;
        Direction up=normal==Direction.DOWN ? facing.getOpposite() : facing;
        if(up.getAxis()==normal.getAxis()) return normal.getAxis().isVertical() ? Direction.NORTH : Direction.UP;
        return up;
    }
    public enum Kind { CHECKMARK, TIMER }
    public enum Mode { TIMER, FOLLOW, TOGGLE }
    public final String port;
    public final Kind kind;
    public Direction up;
    public Mode mode;
    public AntlineRedstoneRole redstoneRole = AntlineRedstoneRole.NONE;
    public SurfaceGrid.Footprint footprint;
    public int duration = 160, idleColor = -1, activeColor = -1;
    public boolean retrigger = true, analog, defaultColors = true;
    private AntlineEndpointState.Checkmark checkmark = new AntlineEndpointState.Checkmark(false,false,0);
    private AntlineEndpointState.Timer timer = new AntlineEndpointState.Timer(0,0,0,false,false);

    public AntlineSurfaceComponent(String port,Kind kind,SurfacePoint center,Direction up) {
        this(port,kind,SurfaceGrid.nearest(center.support(),center.face(),center.position(),2),up);
    }
    public AntlineSurfaceComponent(String port,Kind kind,SurfaceGrid.Footprint footprint,Direction up) {
        this.port=port; this.kind=kind; this.footprint=footprint;
        this.up=up.getAxis()==footprint.origin().face().getAxis() ? footprint.origin().vAxis() : up;
        mode=kind==Kind.TIMER ? Mode.TIMER : Mode.FOLLOW;
    }
    /** Deterministic fallback for old saves; new wires retain their selected attachment. */
    public SurfacePoint anchor() { return footprint.port(up); }
    public List<SurfacePoint> attachments() { return footprint.points(); }
    public SurfacePoint attachment(Vec3 hit) { return IAntlineConnectable.nearestAttachment(attachments(),hit); }
    public SurfacePoint movedAttachment(SurfacePoint previous,AntlineSurfaceComponent edited) {
        if(!footprint.contains(previous)) return edited.attachment(previous.position());
        int column=(previous.u()-footprint.origin().u())/SurfaceGrid.PITCH;
        int row=(previous.v()-footprint.origin().v())/SurfaceGrid.PITCH;
        return new SurfacePoint(edited.footprint.origin().support(),edited.footprint.origin().face(),
                edited.footprint.origin().u()+column*SurfaceGrid.PITCH,edited.footprint.origin().v()+row*SurfaceGrid.PITCH);
    }
    public SurfacePoint center() { return footprint.center(); }
    public double size() { return footprint.size(); }
    public boolean contains(SurfacePoint point) { return footprint.contains(point); }
    public boolean overlaps(AntlineSurfaceComponent other) { return footprint.overlaps(other.footprint); }
    public AntlineSurfaceComponent relocated(SurfaceGrid.Footprint target,Direction up) {
        CompoundTag tag=save(); tag.put("footprint",target.save()); tag.putString("up",up.getName());
        return load(tag);
    }
    public boolean accept(int strength, long now) {
        if (mode == Mode.TIMER) {
            var next = timer.accept(strength,now,duration,retrigger);
            boolean changed = !next.equals(timer); timer = next; return changed;
        }
        var next = checkmark.accept(strength,mode == Mode.TOGGLE);
        boolean changed = !next.equals(checkmark); checkmark = next; return changed;
    }
    public boolean tick(long now) {
        var next = timer.tick(now); boolean changed = !next.equals(timer); timer = next; return changed;
    }
    public int output(long now) { return mode == Mode.TIMER ? timer.output(now,analog) : checkmark.output(); }
    public float fraction(long now, float partial) { return timer.running() ? timer.remaining(now,partial)/timer.duration() : 1; }
    public boolean running() { return mode==Mode.TIMER && timer.running(); }
    public boolean tickSound(long now) { return running() && (now-timer.started())%20==0; }
    public void copyConfiguration(AntlineSurfaceComponent edited) {
        redstoneRole=edited.redstoneRole; mode=edited.mode; duration=edited.duration; retrigger=edited.retrigger; analog=edited.analog;
        defaultColors=edited.defaultColors; idleColor=edited.idleColor; activeColor=edited.activeColor;
    }
    public AABB bounds() { return footprint.bounds(); }
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("port",port); tag.putString("kind",kind.name()); tag.put("footprint",footprint.save()); tag.putString("up",up.getName());
        tag.putInt("footprint_version",2);
        tag.putString("redstone_role",redstoneRole.name());
        tag.putString("mode",mode.name()); tag.putInt("duration",duration); tag.putBoolean("retrigger",retrigger); tag.putBoolean("analog",analog);
        tag.putBoolean("default_colors",defaultColors); tag.putInt("idle",idleColor); tag.putInt("active",activeColor);
        tag.putBoolean("latched",checkmark.latched()); tag.putBoolean("check_previous",checkmark.previousInput()); tag.putInt("check_output",checkmark.output());
        tag.putLong("started",timer.started()); tag.putLong("deadline",timer.deadline()); tag.putInt("captured",timer.captured());
        tag.putBoolean("running",timer.running()); tag.putBoolean("timer_previous",timer.previousInput()); return tag;
    }
    public static AntlineSurfaceComponent load(CompoundTag tag) {
        SurfaceGrid.Footprint footprint;
        if (tag.contains("footprint")) footprint=SurfaceGrid.Footprint.load(tag.getCompound("footprint"));
        else {
            SurfacePoint center=SurfacePoint.load(tag.getCompound(tag.contains("grid_anchor") ? "grid_anchor" : "anchor"));
            boolean centeredLegacy=center.u()==8 && center.v()==8;
            int cells=tag.getBoolean("legacy_compact") || (!tag.contains("footprint_version") && !centeredLegacy) ? 1 : 2;
            footprint=SurfaceGrid.nearest(center.support(),center.face(),center.position(),cells);
        }
        var component=new AntlineSurfaceComponent(tag.getString("port"),Kind.valueOf(tag.getString("kind")),footprint,
                Objects.requireNonNull(Direction.byName(tag.getString("up"))));
        component.redstoneRole = AntlineRedstoneRole.load(tag.getString("redstone_role"));
        component.mode = Mode.valueOf(tag.getString("mode")); component.duration = Math.clamp(tag.getInt("duration"),1,72000);
        component.retrigger = tag.getBoolean("retrigger"); component.analog = tag.getBoolean("analog"); component.defaultColors = tag.getBoolean("default_colors");
        component.idleColor = tag.getInt("idle"); component.activeColor = tag.getInt("active");
        component.checkmark = new AntlineEndpointState.Checkmark(tag.getBoolean("latched"),tag.getBoolean("check_previous"),Math.clamp(tag.getInt("check_output"),0,15));
        component.timer = new AntlineEndpointState.Timer(tag.getLong("started"),tag.getLong("deadline"),Math.clamp(tag.getInt("captured"),0,15),tag.getBoolean("running"),tag.getBoolean("timer_previous"));
        return component;
    }
    /** Copy old block-entity state without changing the graph's saved named port. */
    public void importLegacy(CompoundTag tag, long now) {
        // Legacy blocks were explicitly placed output devices; retain that existing side effect.
        redstoneRole = tag.contains("redstone_role") ? AntlineRedstoneRole.load(tag.getString("redstone_role")) : AntlineRedstoneRole.OUTPUT;
        idleColor = tag.getInt("color"); activeColor = tag.getInt("active_color");
        defaultColors = !tag.contains("default_colors") ? idleColor == -1 && activeColor == -1 : tag.getBoolean("default_colors");
        if (kind == Kind.CHECKMARK) {
            mode = tag.getBoolean("toggle_mode") ? Mode.TOGGLE : Mode.FOLLOW;
            checkmark = new AntlineEndpointState.Checkmark(tag.getBoolean("latched"),tag.getBoolean("previous_input"),tag.getInt("signal"));
        } else {
            duration = Math.clamp(tag.getInt("max_time"),1,72000);
            retrigger = !tag.contains("retrigger") || tag.getBoolean("retrigger"); analog = !tag.contains("analog") || tag.getBoolean("analog");
            timer = new AntlineEndpointState.Timer(tag.contains("started") ? tag.getLong("started") : now,
                    tag.contains("deadline") ? tag.getLong("deadline") : now+tag.getInt("time"),tag.getInt("signal"),tag.getBoolean("running"),tag.getBoolean("previous_input"));
            if (timer.running() && timer.deadline()<=timer.started()) timer=new AntlineEndpointState.Timer(now,now+Math.max(1,tag.getInt("time")),timer.captured(),true,timer.previousInput());
        }
    }
    @Override public List<ConfigurationProperty<?>> getConfigurationProperties(RegistryAccess access) {
        List<ConfigurationProperty<?>> properties = new ArrayList<>();
        properties.add(AntlineConfigurationProperties.integer("grid_column",v -> footprint=SurfaceGrid.square(footprint.origin().support(),footprint.origin().face(),v,footprint.row(),footprint.cells()),() -> footprint.column()));
        properties.add(AntlineConfigurationProperties.integer("grid_row",v -> footprint=SurfaceGrid.square(footprint.origin().support(),footprint.origin().face(),footprint.column(),v,footprint.cells()),() -> footprint.row()));
        properties.add(AntlineConfigurationProperties.choice("orientation",Arrays.stream(Direction.values())
                .filter(d -> d.getAxis()!=footprint.origin().face().getAxis()).map(Enum::name).toList(),
                v -> up=Direction.valueOf(v),() -> up.name()));
        properties.add(AntlineConfigurationProperties.choice("redstone_role",Arrays.stream(AntlineRedstoneRole.values()).map(Enum::name).toList(),
                value -> redstoneRole = AntlineRedstoneRole.valueOf(value),() -> redstoneRole.name()));
        properties.add(AntlineConfigurationProperties.choice("mode",Arrays.stream(Mode.values()).filter(m -> kind == Kind.TIMER || m != Mode.TIMER).map(Enum::name).toList(),
                value -> mode = Mode.valueOf(value),() -> mode.name()));
        if (kind == Kind.TIMER) {
            properties.add(AntlineConfigurationProperties.integer("duration_ticks",v -> duration = Math.clamp(v,1,72000),() -> duration));
            properties.add(AntlineConfigurationProperties.toggle("retrigger",v -> retrigger = v,() -> retrigger));
            properties.add(AntlineConfigurationProperties.toggle("analog",v -> analog = v,() -> analog));
        }
        properties.add(AntlineConfigurationProperties.toggle("default_colors",v -> defaultColors = v,() -> defaultColors));
        properties.add(AntlineConfigurationProperties.color("idle_color",v -> idleColor = v,() -> idleColor));
        properties.add(AntlineConfigurationProperties.color("active_color",v -> activeColor = v,() -> activeColor));
        return properties;
    }
}
