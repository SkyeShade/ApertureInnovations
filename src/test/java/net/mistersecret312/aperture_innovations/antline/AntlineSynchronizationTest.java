package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import io.netty.buffer.Unpooled;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.mistersecret312.aperture_innovations.client.antline.ClientAntlineGraphCache;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import net.mistersecret312.aperture_innovations.network.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AntlineSynchronizationTest
{
    private final UUID graph=UUID.randomUUID();
    private CompoundTag envelope(String action,long revision) {
        CompoundTag t=new CompoundTag(); t.putString("action",action); t.putString("dimension","minecraft:overworld"); t.putUUID("graph",graph); t.putLong("revision",revision); return t;
    }
    @Test void packetCodecsRoundTripAndClientDropsStaleUpdates() {
        ClientAntlineGraphCache.clear(); ClientAntlineGraphCache.receive(envelope("reset",0));
        var point=new SurfacePoint(BlockPos.ZERO,Direction.UP,8,8);
        var a=new AntlineNode(UUID.randomUUID(),point,AntlineNode.Kind.JUNCTION,AntlineNode.ports(AntlineNode.Kind.JUNCTION),"test:channel",1,false,null);
        var b=new AntlineNode(UUID.randomUUID(),new SurfacePoint(BlockPos.ZERO,Direction.UP,12,8),AntlineNode.Kind.JUNCTION,a.ports(),a.channel(),1,false,null);
        var edge=new AntlineEdge(UUID.randomUUID(),a.id(),0,b.id(),0,a.channel(),new SurfacePath(List.of(a.point(),b.point())),AntlineStyle.DEFAULT);
        CompoundTag update=envelope("upsert",2); update.put("edge",edge.save()); ListTag nodes=new ListTag(); nodes.add(a.save()); nodes.add(b.save()); update.put("nodes",nodes);
        var buffer=Unpooled.buffer();
        try {
            ClientboundAntlineGraphPacket.STREAM_CODEC.encode(buffer,new ClientboundAntlineGraphPacket(update));
            var decoded=ClientboundAntlineGraphPacket.STREAM_CODEC.decode(buffer); assertEquals(update,decoded.data());
            ClientAntlineGraphCache.receive(decoded.data()); assertEquals(edge,ClientAntlineGraphCache.EDGES.get(edge.id()));
            CompoundTag stale=envelope("remove",1); stale.putUUID("id",edge.id()); ClientAntlineGraphCache.receive(stale);
            assertTrue(ClientAntlineGraphCache.EDGES.containsKey(edge.id()));
            CompoundTag action=envelope("confirm",2); action.putUUID("session",UUID.randomUUID()); action.putInt("sequence",3);
            ServerboundAntlineActionPacket.STREAM_CODEC.encode(buffer,new ServerboundAntlineActionPacket(action));
            assertEquals(action,ServerboundAntlineActionPacket.STREAM_CODEC.decode(buffer).data());
        } finally { buffer.release(); ClientAntlineGraphCache.clear(); }
    }
    @Test void dimensionSnapshotResetClearsPresentationAndDraft() {
        ClientAntlineGraphCache.receive(envelope("reset",0));
        CompoundTag draft=envelope("draft",0); draft.putUUID("session",UUID.randomUUID()); ClientAntlineGraphCache.receive(draft);
        assertTrue(ClientAntlineGraphCache.draft.hasUUID("session"));
        CompoundTag reset=envelope("reset",0); reset.putString("dimension","minecraft:the_nether"); reset.putUUID("graph",UUID.randomUUID());
        ClientAntlineGraphCache.receive(reset);
        assertEquals(ResourceLocation.parse("minecraft:the_nether"),ClientAntlineGraphCache.dimension);
        assertFalse(ClientAntlineGraphCache.draft.hasUUID("session")); assertTrue(ClientAntlineGraphCache.EDGES.isEmpty());
        ClientAntlineGraphCache.clear();
    }
}
