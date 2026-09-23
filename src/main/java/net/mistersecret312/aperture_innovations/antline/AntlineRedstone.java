package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** A virtual redstone contact on a receiver face. Published atomically before vanilla is notified. */
public final class AntlineRedstone {
    public record Contact(BlockPos receiver, Direction face) {
        public Contact { receiver = receiver.immutable(); }
    }
    private final ServerLevel level;
    private Map<Contact,Integer> outputs = Map.of();
    public AntlineRedstone(ServerLevel level) { this.level = level; }

    public int signal(BlockPos emitter, Direction direction) {
        if (outputs.isEmpty()) return 0;
        BlockPos receiver = emitter.relative(direction.getOpposite());
        int value = outputs.getOrDefault(new Contact(receiver,direction),0);
        if (value == 0) return 0;
        if (!level.hasChunkAt(receiver) || !level.hasChunkAt(emitter)) return 0;
        return value;
    }

    public void publish(Map<Contact,Integer> contacts) {
        Map<Contact,Integer> next = new HashMap<>(contacts);
        Set<Contact> notify = new HashSet<>();
        // A newly loaded, unpowered receiver still needs a notification: its saved block state
        // may say 'on' from before the chunk/server stopped. Keep zero contacts as known receivers.
        for (Contact contact : next.keySet()) if (!outputs.containsKey(contact)) notify.add(contact);
        Set<Contact> all = new HashSet<>(outputs.keySet()); all.addAll(next.keySet());
        for (Contact contact : all) if (!Objects.equals(outputs.getOrDefault(contact,0),next.getOrDefault(contact,0))) notify.add(contact);
        outputs = Map.copyOf(next);
        for (Contact contact : notify) {
            BlockPos pos = contact.receiver();
            if (!level.hasChunkAt(pos)) continue;
            // Receiving blocks retain control of their own state, delays, sounds and scheduled ticks.
            level.neighborChanged(pos,Blocks.REDSTONE_WIRE,pos.relative(contact.face()));
            // updateNeighborsAt would visit unloaded adjacent chunks and renew their tickets.
            for (Direction direction : Direction.values()) {
                BlockPos neighbor = pos.relative(direction);
                if (level.hasChunkAt(neighbor)) level.neighborChanged(neighbor,Blocks.REDSTONE_WIRE,pos);
            }
        }
    }
}
