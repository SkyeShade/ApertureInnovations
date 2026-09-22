package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.nbt.*;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;

public final class AntlinePlacementSession
{
    public final UUID id = UUID.randomUUID();
    public final long revision;
    public final List<SurfacePoint> points = new ArrayList<>();
    public final AntlineNode start;
    public final int startPort;
    public AntlineNode destination;
    public int destinationPort;
    public SurfacePath candidate;
    public UUID startSplit, destinationSplit;
    public int sequence;
    public long touched;
    public AntlinePlacementSession(long revision, AntlineNode start, int port, long now) {
        this.revision = revision; this.start = start; startPort = port; touched = now; points.add(start.point());
    }
    public void undo() {
        if (destination != null) { destination = null; candidate = null; destinationSplit = null; }
        else if (points.size() > 1) points.removeLast();
        sequence++;
    }
    public CompoundTag savePreview() {
        CompoundTag t = new CompoundTag(); t.putUUID("session",id); t.putInt("sequence",sequence);
        ListTag list = new ListTag(); points.forEach(p -> list.add(p.save())); t.put("points",list);
        if (candidate != null) t.put("candidate",candidate.save());
        if (destination != null) t.put("destination",destination.point().save());
        return t;
    }
}
