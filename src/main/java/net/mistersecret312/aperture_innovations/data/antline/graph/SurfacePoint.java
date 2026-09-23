package net.mistersecret312.aperture_innovations.data.antline.graph;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/** Integer identity on the outward face of a supporting block. */
public record SurfacePoint(BlockPos support, Direction face, int u, int v)
{
    public SurfacePoint {
        support = support.immutable();
        if (u < 0 || u > 16 || v < 0 || v > 16) throw new IllegalArgumentException("Face coordinates outside 0..16");
    }
    public Direction uAxis() { return face.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST; }
    public Direction vAxis() { return face.getAxis() == Direction.Axis.Y ? Direction.SOUTH : Direction.UP; }
    public Vec3 position() {
        double normal = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
        return Vec3.atLowerCornerOf(support).add(switch (face.getAxis()) {
            case X -> new Vec3(normal, v / 16.0, u / 16.0);
            case Y -> new Vec3(u / 16.0, normal, v / 16.0);
            case Z -> new Vec3(u / 16.0, v / 16.0, normal);
        });
    }
    public record Coordinates(double u,double v) {}
    public static Coordinates project(BlockPos support,Direction face,Vec3 position) {
        Vec3 local=position.subtract(Vec3.atLowerCornerOf(support));
        return new Coordinates(face.getAxis()==Direction.Axis.X ? local.z : local.x,
                face.getAxis()==Direction.Axis.Y ? local.z : local.y);
    }
    public static SurfacePoint at(BlockPos support, Direction face, Vec3 position) {
        var uv=project(support,face,position);
        return new SurfacePoint(support,face,SurfaceGrid.snap(uv.u()),SurfaceGrid.snap(uv.v()));
    }
    /** Quarter-block pitch, with block edges halfway between the outermost dots. */
    public boolean centered() { return u % 4 == 2 && v % 4 == 2; }
    public boolean legacy() { return u % 4 == 0 && v % 4 == 0; }
    public static SurfacePoint legacyAt(BlockPos support, Direction face, Vec3 position) {
        Vec3 local = position.subtract(Vec3.atLowerCornerOf(support));
        double u = face.getAxis() == Direction.Axis.X ? local.z : local.x;
        double v = face.getAxis() == Direction.Axis.Y ? local.z : local.y;
        return new SurfacePoint(support,face,Math.clamp(Math.round(u*4)*4,0,16),Math.clamp(Math.round(v*4)*4,0,16));
    }
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("support", support.asLong()); tag.putString("face", face.getName());
        tag.putInt("u", u); tag.putInt("v", v); return tag;
    }
    public static SurfacePoint load(CompoundTag tag) {
        Direction face = Direction.byName(tag.getString("face"));
        if (face == null) throw new IllegalArgumentException("Unknown surface face");
        return new SurfacePoint(BlockPos.of(tag.getLong("support")), face, tag.getInt("u"), tag.getInt("v"));
    }
}
