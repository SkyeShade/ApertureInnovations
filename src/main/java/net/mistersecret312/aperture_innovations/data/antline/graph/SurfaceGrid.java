package net.mistersecret312.aperture_innovations.data.antline.graph;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.*;

/** Four cell centers per face: 2, 6, 10, 14 sixteenths. Component geometry derives from cells. */
public final class SurfaceGrid {
    public static final int CELLS = 4, PITCH = 4, INSET = 2;
    private SurfaceGrid() {}
    public static int coordinate(int cell) {
        if (cell < 0 || cell >= CELLS) throw new IllegalArgumentException("Grid cell outside 0..3");
        return INSET + cell*PITCH;
    }
    public static int snap(double coordinate) {
        return SurfaceGrid.coordinate(Math.clamp(Math.round((coordinate*16-INSET)/PITCH),0,3));
    }
    public static Footprint square(BlockPos support,Direction face,int column,int row,int cells) {
        return new Footprint(new SurfacePoint(support,face,coordinate(column),coordinate(row)),cells);
    }
    public static Footprint nearest(BlockPos support,Direction face,Vec3 cursor,int cells) {
        var uv=SurfacePoint.project(support,face,cursor);
        int firstCenter=INSET+(cells-1)*PITCH/2;
        int column=Math.clamp(Math.round((uv.u()*16-firstCenter)/PITCH),0,CELLS-cells);
        int row=Math.clamp(Math.round((uv.v()*16-firstCenter)/PITCH),0,CELLS-cells);
        return square(support,face,column,row,cells);
    }
    public record Footprint(SurfacePoint origin,int cells) {
        public Footprint {
            if (!origin.centered() || cells<1 || cells>CELLS
                    || origin.u()+(cells-1)*PITCH>14 || origin.v()+(cells-1)*PITCH>14)
                throw new IllegalArgumentException("Footprint outside face grid");
        }
        public int column() { return (origin.u()-INSET)/PITCH; }
        public int row() { return (origin.v()-INSET)/PITCH; }
        public double size() { return cells/(double)CELLS; }
        public SurfacePoint center() {
            int offset=(cells-1)*PITCH/2;
            return new SurfacePoint(origin.support(),origin.face(),origin.u()+offset,origin.v()+offset);
        }
        public List<SurfacePoint> points() {
            List<SurfacePoint> points=new ArrayList<>();
            for(int v=0;v<cells;v++) for(int u=0;u<cells;u++)
                points.add(new SurfacePoint(origin.support(),origin.face(),origin.u()+u*PITCH,origin.v()+v*PITCH));
            return List.copyOf(points);
        }
        public boolean contains(SurfacePoint point) { return points().contains(point); }
        public boolean overlaps(Footprint other) {
            return origin.support().equals(other.origin.support()) && origin.face()==other.origin.face()
                    && column()<other.column()+other.cells && other.column()<column()+cells
                    && row()<other.row()+other.cells && other.row()<row()+cells;
        }
        /** One named bidirectional port, on the bottom-left occupied dot when viewed upright. */
        public SurfacePoint port(Direction up) {
            if(up.getAxis()==origin.face().getAxis()) throw new IllegalArgumentException("Texture up must be tangent");
            Vec3 vertical=Vec3.atLowerCornerOf(up.getNormal());
            Vec3 right=vertical.cross(Vec3.atLowerCornerOf(origin.face().getNormal()));
            return points().stream().min(Comparator.comparingDouble(p ->
                    p.position().subtract(center().position()).dot(vertical.add(right)))).orElseThrow();
        }
        public AABB bounds() {
            Vec3 normal=Vec3.atLowerCornerOf(origin.face().getNormal());
            Vec3 center=center().position().add(normal.scale(1.0/64));
            double half=size()/2-.005;
            return new AABB(center,center).inflate(normal.x==0?half:1.0/64,
                    normal.y==0?half:1.0/64,normal.z==0?half:1.0/64);
        }
        public CompoundTag save() {
            CompoundTag tag=new CompoundTag(); tag.put("origin",origin.save()); tag.putInt("cells",cells); return tag;
        }
        public static Footprint load(CompoundTag tag) { return new Footprint(SurfacePoint.load(tag.getCompound("origin")),tag.getInt("cells")); }
    }
}
