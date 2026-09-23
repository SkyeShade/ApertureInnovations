package net.mistersecret312.aperture_innovations.items;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.mistersecret312.aperture_innovations.antline.*;
import net.mistersecret312.aperture_innovations.block_entities.*;
import net.mistersecret312.aperture_innovations.data.antline.graph.SurfacePoint;
import net.mistersecret312.aperture_innovations.data.antline.graph.SurfaceGrid;
import net.mistersecret312.aperture_innovations.init.BlockInit;

/** Keeps the existing item IDs while placing independent grid entries. */
public final class AntlineSurfaceItem extends BlockItem {
    private final AntlineSurfaceComponent.Kind kind;
    public AntlineSurfaceItem(Block block, Properties properties, AntlineSurfaceComponent.Kind kind) { super(block,properties); this.kind = kind; }
    public record Placement(AntlineSurfaceComponent component,BlockPos holder,boolean valid) {}
    /** Shared by the item action and client preview; never mutates blocks. */
    public Placement placement(UseOnContext context) {
        Level level=context.getLevel();
        BlockPos support=context.getClickedPos(); Direction face=context.getClickedFace();
        var existing=level.getBlockEntity(support);
        if(existing instanceof AntlineSurfaceBlockEntity holder) {
            SurfacePoint point=holder.antlinePoint(support,face,context.getClickLocation());
            support=point.support(); face=point.face();
        } else if(existing instanceof IAntlineSurfaceComponent legacy) {
            face=legacy.getNormal(); support=support.relative(face.getOpposite());
        }
        var footprint=SurfaceGrid.nearest(support,face,context.getClickLocation(),2);
        var component=new AntlineSurfaceComponent(UUID.randomUUID().toString(),kind,footprint,
                AntlineSurfaceComponent.placementUp(face,context.getHorizontalDirection()));
        BlockPos holderPos=support.relative(face);
        var occupant=level.getBlockEntity(holderPos);
        boolean valid=level.getBlockState(support).isFaceSturdy(level,support,face)
                && (context.getPlayer()==null || level.mayInteract(context.getPlayer(),holderPos));
        if(occupant instanceof AntlineSurfaceBlockEntity holder) valid &= holder.canAdd(component);
        else if(occupant instanceof IAntlineSurfaceComponent) valid &= !component.overlaps(legacyComponent(level,holderPos));
        else valid &= level.getBlockState(holderPos).canBeReplaced();
        return new Placement(component,holderPos,valid);
    }
    @Override public InteractionResult useOn(UseOnContext context) {
        Placement placement=placement(context);
        if(!placement.valid()) return InteractionResult.FAIL;
        Level level=context.getLevel();
        if(level.isClientSide()) return InteractionResult.SUCCESS;
        if(!holder(level,placement.holder()).add(placement.component())) return InteractionResult.FAIL;
        if(context.getPlayer()==null || !context.getPlayer().isCreative()) context.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }
    public static AntlineSurfaceBlockEntity holder(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof AntlineSurfaceBlockEntity holder) return holder;
        var migrated=legacyComponent(level,pos);
        level.setBlock(pos,BlockInit.ANTLINE_SURFACE.get().defaultBlockState(),3);
        var holder = (AntlineSurfaceBlockEntity)level.getBlockEntity(pos);
        if (migrated != null) holder.add(migrated);
        return holder;
    }
    public static AntlineSurfaceComponent legacyComponent(Level level, BlockPos pos) {
        var previous = level.getBlockEntity(pos);
        AntlineSurfaceComponent migrated = null;
        if (previous instanceof IAntlineSurfaceComponent component) {
            var kind = previous instanceof AntlineTimerBlockEntity ? AntlineSurfaceComponent.Kind.TIMER : AntlineSurfaceComponent.Kind.CHECKMARK;
            Direction up = previous instanceof AntlineTimerBlockEntity timer ? timer.getFacing() : ((AntlineOutputBlockEntity)previous).getFacing();
            migrated = new AntlineSurfaceComponent("signal",kind,component.surfaceFootprint(pos),AntlineSurfaceComponent.legacyUp(component.getNormal(),up));
            migrated.importLegacy(previous.saveWithoutMetadata(level.registryAccess()),level.getGameTime());
        }
        return migrated;
    }
}
