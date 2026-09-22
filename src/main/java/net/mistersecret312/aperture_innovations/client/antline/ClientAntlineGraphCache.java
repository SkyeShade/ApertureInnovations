package net.mistersecret312.aperture_innovations.client.antline;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;

public final class ClientAntlineGraphCache
{
    public static final Map<UUID,AntlineEdge> EDGES = new LinkedHashMap<>();
    public static final Map<UUID,AntlineNode> NODES = new LinkedHashMap<>();
    public static final Map<UUID,Integer> SIGNALS = new HashMap<>();
    public static final Set<UUID> UNAVAILABLE = new HashSet<>(), FAULTS = new HashSet<>();
    public static ResourceLocation dimension;
    public static UUID graphId;
    public static long revision, geometryVersion;
    public static CompoundTag draft = new CompoundTag();
    public static void clear() {
        EDGES.clear(); NODES.clear(); SIGNALS.clear(); UNAVAILABLE.clear(); FAULTS.clear();
        graphId = null; dimension = null; revision = 0; geometryVersion++; draft = new CompoundTag();
    }
    public static void receive(CompoundTag t) {
        String action = t.getString("action");
        if (action.equals("reset")) { clear(); dimension = ResourceLocation.parse(t.getString("dimension")); graphId = t.getUUID("graph"); }
        if (dimension == null || !dimension.toString().equals(t.getString("dimension")) || !graphId.equals(t.getUUID("graph"))) return;
        if (t.getLong("revision") < revision) return;
        revision = Math.max(revision,t.getLong("revision"));
        if (action.equals("upsert")) {
            AntlineEdge e = AntlineEdge.load(t.getCompound("edge"));
            AntlineEdge previous = EDGES.put(e.id(),e);
            if (previous == null || !previous.path().equals(e.path())) geometryVersion++;
            for (Tag tag : t.getList("nodes",Tag.TAG_COMPOUND)) { AntlineNode n = AntlineNode.load((CompoundTag)tag); NODES.put(n.id(),n); }
        }
        if (action.equals("remove")) {
            UUID id = t.getUUID("id"); EDGES.remove(id); SIGNALS.remove(id); UNAVAILABLE.remove(id); FAULTS.remove(id); geometryVersion++;
            NODES.keySet().removeIf(n -> EDGES.values().stream().noneMatch(e -> e.from().equals(n) || e.to().equals(n)));
        }
        if (action.equals("state")) for (Tag tag : t.getList("states",Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag)tag; UUID id = s.getUUID("id"); if (!EDGES.containsKey(id)) continue;
            SIGNALS.put(id,Math.clamp(s.getInt("signal"),0,15));
            if (s.getBoolean("unavailable")) UNAVAILABLE.add(id); else UNAVAILABLE.remove(id);
            if (s.getBoolean("fault")) FAULTS.add(id); else FAULTS.remove(id);
        }
        if (action.equals("draft")) draft = t.copy();
    }
    public record Pick(UUID id, boolean node, double distance) {}
    public static Pick pick(Vec3 eye, Vec3 end) {
        Pick nearest = null;
        for (AntlineNode n : NODES.values()) {
            double distance = rayDistance(eye,end,n.point().position());
            if (distance < .18 && (nearest == null || distance < nearest.distance())) nearest = new Pick(n.id(),true,distance);
        }
        if (nearest != null) return nearest;
        for (AntlineEdge e : EDGES.values()) for (SurfacePoint p : e.path().points()) {
            double distance = rayDistance(eye,end,p.position());
            if (distance < .13 && (nearest == null || distance < nearest.distance())) nearest = new Pick(e.id(),false,distance);
        }
        return nearest;
    }
    private static double rayDistance(Vec3 a, Vec3 b, Vec3 p) {
        Vec3 d = b.subtract(a); double t = Math.clamp(p.subtract(a).dot(d)/Math.max(1e-8,d.lengthSqr()),0,1);
        return p.distanceTo(a.add(d.scale(t)));
    }
}
