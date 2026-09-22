package net.mistersecret312.aperture_innovations.blocks;
import net.minecraft.world.phys.shapes.*;

/** Shared physical endpoint plates, independent of the legacy path block. */
public final class AntlineEndpointShapes
{
    public static final VoxelShape SHAPE_UP = Shapes.box(0,0,0,1,.0625,1);
    public static final VoxelShape SHAPE_DOWN = Shapes.box(0,.9375,0,1,1,1);
    public static final VoxelShape SHAPE_NORTH = Shapes.box(0,0,.9375,1,1,1);
    public static final VoxelShape SHAPE_SOUTH = Shapes.box(0,0,0,1,1,.0625);
    public static final VoxelShape SHAPE_EAST = Shapes.box(0,0,0,.0625,1,1);
    public static final VoxelShape SHAPE_WEST = Shapes.box(.9375,0,0,1,1,1);
}
