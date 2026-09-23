package net.mistersecret312.aperture_innovations.data.antline.graph;
import java.util.List;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.CompoundTag;

/** Ordered surface samples. Centered samples straddle a crease; legacy samples may lie on it. */
public record SurfacePath(List<SurfacePoint> points)
{
    public static final int MAX_POINTS = 1024;
    public SurfacePath {
        points = List.copyOf(points);
        if (points.size() < 2 || points.size() > MAX_POINTS) throw new IllegalArgumentException("Invalid path size");
    }
    public ListTag save() { ListTag list = new ListTag(); points.forEach(p -> list.add(p.save())); return list; }
    public static SurfacePath load(ListTag list) {
        if (list.size() > MAX_POINTS) throw new IllegalArgumentException("Path too large");
        return new SurfacePath(list.stream().map(t -> SurfacePoint.load((CompoundTag)t)).toList());
    }
}
