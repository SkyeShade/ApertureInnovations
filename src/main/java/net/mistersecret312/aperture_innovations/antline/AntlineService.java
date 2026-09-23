package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.mistersecret312.aperture_innovations.ApertureInnovations;
import net.mistersecret312.aperture_innovations.data.AntlineData;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import net.mistersecret312.aperture_innovations.init.DataComponentInit;
import net.mistersecret312.aperture_innovations.items.MultiToolItem;
import net.mistersecret312.aperture_innovations.network.ClientboundAntlineGraphPacket;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = ApertureInnovations.MODID)
public final class AntlineService
{
    private static final Map<ServerLevel,AntlineService> SERVICES = new IdentityHashMap<>();
    private final ServerLevel level;
    private final AntlineRuntime runtime;
    private final AntlineRedstone redstone;
    private final AntlineWorldAccess world;
    private boolean updating, pending;
    private final Map<UUID,AntlinePlacementSession> sessions = new HashMap<>();
    private final Map<UUID,View> views = new HashMap<>();
    private final Map<UUID,Long> lastActions = new HashMap<>();
    private final Map<UUID,Long> lastResyncs = new HashMap<>();
    private AntlineSignalEngine engine;
    private long compiledRevision = -1;
    private Map<AntlineSignalEngine.Address,Integer> lastSources = Map.of();
    private final Map<AntlineEndpointRef,Integer> delivered = new HashMap<>();
    private final Map<AntlineEndpointRef,Object> endpointInstances = new HashMap<>();
    private final Map<AntlineEndpointRef.DeviceAddress,AntlineEndpointRef> deliveryAddresses = new HashMap<>();
    private AntlineSignalEngine.Result result;
    private static final class View {
        final Map<UUID,AntlineEdge> edges = new HashMap<>();
        final Map<UUID,AntlineNode> nodes = new HashMap<>();
        final Map<UUID,Integer> states = new HashMap<>();
        long revision = -1;
    }
    private AntlineService(ServerLevel level) { this.level = level; runtime = new AntlineRuntime(AntlineData.get(level).graph(level)); redstone = new AntlineRedstone(level); world = new AntlineWorldAccess(level); }
    public static AntlineService get(ServerLevel level) { return SERVICES.computeIfAbsent(level,AntlineService::new); }
    @SubscribeEvent public static void tickLevel(LevelTickEvent.Post event) { if (event.getLevel() instanceof ServerLevel level) get(level).tick(); }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) { if (event.getLevel() instanceof ServerLevel level) SERVICES.remove(level); }
    @SubscribeEvent public static void neighbors(BlockEvent.NeighborNotifyEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            AntlineService service = SERVICES.get(level);
            if (service != null && service.runtime.watches(event.getPos())) service.updateSignals();
        }
    }
    public static int redstoneSignal(ServerLevel level, BlockPos pos, Direction direction) {
        AntlineService service = SERVICES.get(level);
        return service == null ? 0 : service.redstone.signal(pos,direction);
    }
    public static int directRedstoneSignal(ServerLevel level, BlockPos pos, Direction direction) {
        // A contact mounted at a native emitter must not drive back through that emitter's
        // attachment and turn its own torch off. Native emitters keep their own strong-power rules.
        AntlineService service = SERVICES.get(level);
        if (service == null || service.redstone.signal(pos,direction) == 0 || service.world.getBlockState(pos).isSignalSource()) return 0;
        return 15;
    }
    public static ItemStack tool(ServerPlayer player) {
        if (player.getMainHandItem().getItem() instanceof MultiToolItem) return player.getMainHandItem();
        if (player.getOffhandItem().getItem() instanceof MultiToolItem) return player.getOffhandItem();
        return ItemStack.EMPTY;
    }
    public static boolean drawing(ItemStack stack) { return stack.getOrDefault(DataComponentInit.ANTLINE_DRAW,false); }
    private AntlineGraph graph() { return runtime.graph; }

    private void tick() {
        updateSignals();
        synchronizePlayers();
    }

    /** Reentrant neighbor callbacks enqueue another pass instead of recursing. Tick polling also covers chunk reloads. */
    public void updateSignals() {
        if (updating) { pending = true; return; }
        updating = true;
        try {
            int budget = 64;
            do { pending = false; settleSignals(); } while (pending && --budget > 0);
        } finally { updating = false; }
    }

    private void settleSignals() {
        if (AntlineEndpointGeometry.reconcile(level,graph())) AntlineData.get(level).setDirty();
        runtime.index();
        Set<UUID> unavailable = unavailableEdges();
        boolean recompile = compiledRevision != graph().revision() || !runtime.unavailable.equals(unavailable);
        runtime.unavailable.clear(); runtime.unavailable.addAll(unavailable);
        if (recompile) { engine = new AntlineSignalEngine(graph(),unavailable); compiledRevision = graph().revision(); }
        Map<AntlineSignalEngine.Address,Integer> sources = sampleSources();
        if (recompile || result == null || !sources.equals(lastSources)) {
            result = engine.settle(sources); lastSources = Map.copyOf(sources);
            runtime.signals.clear(); runtime.signals.putAll(result.edges()); runtime.faults.clear(); runtime.faults.addAll(result.faults());
        }
        Map<AntlineEndpointRef,Integer> inputs = endpointInputs();
        deliverInputs(inputs);
        Map<AntlineRedstone.Contact,Integer> contacts = configuredOutputs();
        redstone.publish(contacts);
        deliveryAddresses.values().removeIf(ref -> !inputs.containsKey(ref));
    }
    private Set<UUID> unavailableEdges() {
        Set<UUID> unavailable = new HashSet<>();
        Map<SurfacePoint,Boolean> surfaces = new HashMap<>();
        for (AntlineEdge edge : graph().edges().values()) if (!endpointAvailable(graph().nodes().get(edge.from()))
                || !endpointAvailable(graph().nodes().get(edge.to()))
                || edge.path().points().stream().anyMatch(p -> !surfaces.computeIfAbsent(p,q -> SurfacePathfinder.available(level,q)))) unavailable.add(edge.id());
        return unavailable;
    }

    private boolean isCustomEndpoint(AntlineNode node) {
        return node.endpoint() != null && world.getBlockEntity(node.endpoint().position()) instanceof IAntlineConnectable;
    }

    private Map<AntlineSignalEngine.Address,Integer> sampleSources() {
        Map<AntlineSignalEngine.Address,Integer> sources = new HashMap<>();
        AntlineRedstoneInput vanilla = new AntlineRedstoneInput(level);
        for (AntlineNode node : graph().nodes().values()) {
            if (!SurfacePathfinder.available(level,node.point())) continue;
            boolean device = isCustomEndpoint(node);
            if (device) {
                sources.put(new AntlineSignalEngine.Address(node.id(),node.outputPort()),AntlineEndpointResolver.sample(level,node.endpoint()) > 0 ? 15 : 0);
            }
            if (node.redstoneRole() == AntlineRedstoneRole.INPUT) {
                int strength = node.endpoint() == null || device ? vanilla.at(node.point()) : AntlineEndpointResolver.sample(level,node.endpoint());
                int port = node.gate() ? node.inputPort() : node.ports().stream().filter(p -> p.role() != AntlineNode.Role.INPUT).mapToInt(AntlineNode.Port::index).min().orElse(0);
                sources.merge(new AntlineSignalEngine.Address(node.id(),port),strength > 0 ? 15 : 0,Math::max);
            }
        }
        return sources;
    }

    private Map<AntlineEndpointRef,Integer> endpointInputs() {
        Map<AntlineEndpointRef,Integer> inputs = new HashMap<>();
        for (AntlineNode node : graph().nodes().values()) if (node.endpoint() != null && AntlineEndpointResolver.available(level,node.endpoint()))
            inputs.merge(deliveryAddress(node.endpoint()),result.ports().getOrDefault(new AntlineSignalEngine.Address(node.id(),node.inputPort()),0),Math::max);
        // Deleting an edge while its receiver is unloaded must still clear that receiver after a restart.
        for (AntlineEndpointRef ref : new ArrayList<>(graph().pendingDisconnects())) {
            if (!level.hasChunkAt(ref.position())) continue;
            if (AntlineEndpointResolver.available(level,ref)) inputs.putIfAbsent(deliveryAddress(ref),0);
            graph().acknowledgeDisconnect(ref); AntlineData.get(level).setDirty();
        }
        return inputs;
    }

    private void deliverInputs(Map<AntlineEndpointRef,Integer> inputs) {
        for (AntlineEndpointRef old : new ArrayList<>(delivered.keySet())) if (!inputs.containsKey(old)) {
            AntlineEndpointResolver.apply(level,old,0); delivered.remove(old); endpointInstances.remove(old);
        }
        inputs.forEach((ref,strength) -> {
            Object instance = world.getBlockEntity(ref.position());
            if (instance == null) instance = world.getBlockState(ref.position()).getBlock();
            if (endpointInstances.get(ref) != instance) { delivered.remove(ref); endpointInstances.put(ref,instance); }
            if (!Objects.equals(delivered.get(ref),strength)) {
                delivered.put(ref,strength);
                AntlineEndpointResolver.apply(level,ref,strength);
                pending = true; // Stateful components may have changed an output for a downstream network.
            }
        });
    }

    private Map<AntlineRedstone.Contact,Integer> configuredOutputs() {
        Map<AntlineRedstone.Contact,Integer> contacts = new HashMap<>();
        for (AntlineNode node : graph().nodes().values()) {
            if (node.redstoneRole() != AntlineRedstoneRole.OUTPUT || !SurfacePathfinder.available(level,node.point())) continue;
            boolean device = isCustomEndpoint(node);
            int strength = node.ports().stream()
                    .filter(p -> node.endpoint() != null ? p.role() == AntlineNode.Role.INPUT : p.role() != AntlineNode.Role.INPUT)
                    .mapToInt(p -> result.ports().getOrDefault(new AntlineSignalEngine.Address(node.id(),p.index()),0)).max().orElse(0);
            AntlineRedstone.Contact contact = node.endpoint() == null || device
                    ? new AntlineRedstone.Contact(node.point().support(),node.point().face())
                    : new AntlineRedstone.Contact(node.endpoint().position(),node.endpoint().face());
            contacts.merge(contact,strength > 0 ? 15 : 0,Math::max);
        }
        return contacts;
    }

    private AntlineEndpointRef deliveryAddress(AntlineEndpointRef ref) {
        // Vanilla contacts are directional. A custom named input is delivered once, across all its faces.
        if (!(world.getBlockEntity(ref.position()) instanceof IAntlineConnectable)) return ref;
        return deliveryAddresses.compute(ref.deviceAddress(),(key,previous) ->
                previous != null && AntlineEndpointResolver.available(level,previous) ? previous : ref);
    }
    private boolean endpointAvailable(AntlineNode node) {
        return node.endpoint() == null || AntlineEndpointResolver.available(level,node.endpoint());
    }
    private void synchronizePlayers() {
        Set<UUID> players = new HashSet<>();
        for (ServerPlayer player : level.players()) {
            players.add(player.getUUID());
            AntlinePlacementSession session = sessions.get(player.getUUID());
            if (session != null && (tool(player).isEmpty() || !drawing(tool(player)) || player.isDeadOrDying() || level.getGameTime()-session.touched > 1200)) cancel(player,"Draft cancelled");
            if (level.getGameTime()%5 == 0 || !views.containsKey(player.getUUID()) || views.get(player.getUUID()).revision != graph().revision()) synchronize(player);
        }
        sessions.keySet().retainAll(players); views.keySet().retainAll(players); lastActions.keySet().retainAll(players); lastResyncs.keySet().retainAll(players);
    }

    private CompoundTag envelope(String action) {
        CompoundTag t = new CompoundTag(); t.putString("action",action); t.putString("dimension",graph().dimension().toString());
        t.putUUID("graph",graph().id()); t.putLong("revision",graph().revision()); return t;
    }
    private void send(ServerPlayer player, CompoundTag tag) { PacketDistributor.sendToPlayer(player,new ClientboundAntlineGraphPacket(tag)); }
    private void synchronize(ServerPlayer player) {
        View view = views.get(player.getUUID());
        if (view == null) { view = new View(); views.put(player.getUUID(),view); send(player,envelope("reset")); }
        runtime.index();
        Set<UUID> visible = new TreeSet<>();
        int radius = Math.min(8,level.getServer().getPlayerList().getViewDistance()); ChunkPos center = player.chunkPosition();
        for (int x = center.x-radius; x <= center.x+radius; x++) for (int z = center.z-radius; z <= center.z+radius; z++)
            if (level.hasChunk(x,z)) visible.addAll(runtime.chunks.getOrDefault(ChunkPos.asLong(x,z),Set.of()));
        for (UUID id : new ArrayList<>(view.edges.keySet())) if (!visible.contains(id)) {
            CompoundTag t = envelope("remove"); t.putUUID("id",id); send(player,t); view.edges.remove(id); view.states.remove(id);
        }
        ListTag states = new ListTag();
        for (UUID id : visible) {
            AntlineEdge edge = graph().edges().get(id);
            AntlineNode from = graph().nodes().get(edge.from()), to = graph().nodes().get(edge.to());
            if (!edge.equals(view.edges.get(id)) || !from.equals(view.nodes.get(from.id())) || !to.equals(view.nodes.get(to.id()))) {
                CompoundTag t = envelope("upsert"); t.put("edge",edge.save()); ListTag nodes = new ListTag();
                nodes.add(graph().nodes().get(edge.from()).save()); nodes.add(graph().nodes().get(edge.to()).save()); t.put("nodes",nodes);
                send(player,t); view.edges.put(id,edge); view.nodes.put(from.id(),from); view.nodes.put(to.id(),to);
            }
            int strength = runtime.signals.getOrDefault(id,0), state = strength | (runtime.unavailable.contains(id) ? 16 : 0) | (runtime.faults.contains(id) ? 32 : 0);
            if (!Objects.equals(view.states.get(id),state)) {
                CompoundTag s = new CompoundTag(); s.putUUID("id",id); s.putInt("signal",strength); s.putBoolean("unavailable",(state&16)!=0); s.putBoolean("fault",(state&32)!=0); states.add(s); view.states.put(id,state);
            }
            if (states.size() >= 128) { CompoundTag t = envelope("state"); t.put("states",states); send(player,t); states = new ListTag(); }
        }
        if (!states.isEmpty()) { CompoundTag t = envelope("state"); t.put("states",states); send(player,t); }
        if (view.revision != graph().revision()) send(player,envelope("revision"));
        view.revision = graph().revision();
    }

    public void action(ServerPlayer player, CompoundTag request) {
        if (request.getString("action").equals("resync")) {
            if (level.getGameTime()-lastResyncs.getOrDefault(player.getUUID(),-100L) >= 20) {
                lastResyncs.put(player.getUUID(),level.getGameTime()); views.remove(player.getUUID()); synchronize(player);
            }
            return;
        }
        if (request.getString("action").equals("cancel")) { cancel(player,"Draft cancelled"); return; }
        ItemStack stack = tool(player);
        if (stack.isEmpty() || player.isSpectator() || !level.dimension().location().toString().equals(request.getString("dimension"))) return;
        long now = level.getGameTime();
        if (lastActions.getOrDefault(player.getUUID(),-1L) == now) return;
        lastActions.put(player.getUUID(),now);
        String action = request.getString("action");
        if (action.equals("surface_configure")) {
            if (!drawing(stack)) configureSurface(player,request);
            return;
        }
        if (action.equals("mode")) {
            stack.set(DataComponentInit.ANTLINE_DRAW,!drawing(stack)); cancel(player, drawing(stack) ? "Draw Antline: right-click start and finish; Shift-click adds a waypoint; X cancels" : "Configure mode"); return;
        }
        if (action.equals("configure") || action.equals("delete")) {
            if (!drawing(stack)) configure(player,request,action.equals("delete")); return;
        }
        if (!drawing(stack)) return;
        AntlinePlacementSession session = sessions.get(player.getUUID());
        if (session != null && (!request.hasUUID("session") || !session.id.equals(request.getUUID("session")) || session.sequence != request.getInt("sequence"))) { preview(player,session,"Stale draft; refreshed"); return; }
        if (request.getLong("revision") != graph().revision() || session != null && session.revision != graph().revision()) { cancel(player,"Antline graph changed; start again"); synchronize(player); return; }
        try {
            if (action.equals("undo")) {
                if (session == null) return;
                if (session.points.size() == 1) cancel(player,"Draft cancelled");
                else { session.undo(); preview(player,session,"Last point removed"); } return;
            }
            if (!action.equals("click")) return;
            Vec3 eye = player.getEyePosition(), end = eye.add(player.getLookAngle().scale(player.blockInteractionRange()));
            BlockHitResult hit = level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
            if (hit.getType() != HitResult.Type.BLOCK || !level.mayInteract(player,hit.getBlockPos())) return;
            SurfacePoint point = AntlineEndpointResolver.point(level,hit.getBlockPos(),hit.getDirection(),hit.getLocation());
            if (!request.getBoolean("independent") && AntlineEndpointResolver.gridPort(level,point)==null) point = AntlineAnchors.snap(point,graph().nodes().values(),graph().edges().values());
            if (!reachable(player,point) || !SurfacePathfinder.available(level,point)) { message(player,"Aim at a loaded, exposed supporting face"); return; }
            int selected = request.contains("port") ? request.getInt("port") : -1;
            if (selected < -1 || selected > 3) return;
            if (session == null) {
                Anchor anchor = node(point,request.getBoolean("independent")); AntlineNode start = anchor.node();
                int port = selectPort(start,selected,AntlineNode.Role.OUTPUT);
                session = new AntlinePlacementSession(graph().revision(),start,port,now); session.startAutomatic = selected == -1; session.startSplit = anchor.split(); sessions.put(player.getUUID(),session); preview(player,session,"Start selected"); return;
            }
            if (request.getBoolean("waypoint")) {
                if (session.points.size() > SurfacePathfinder.MAX_WAYPOINTS) { message(player,"At most eight waypoints"); return; }
                session.points.add(point); session.sequence++; session.touched = now; preview(player,session,"Waypoint added"); return;
            }
            Anchor anchor = node(point,request.getBoolean("independent")); AntlineNode destination = anchor.node();
            int port = selectPort(destination,selected,session.start.port(session.startPort).role() == AntlineNode.Role.INPUT ? AntlineNode.Role.OUTPUT : AntlineNode.Role.INPUT);
            var start=session.start;
            int startPort=AntlineConnections.matchStart(graph(),start,session.startPort,session.startAutomatic,destination,port,
                    p -> start.endpoint()==null || AntlineEndpointResolver.supports(level,start.endpoint(),p));
            if (!session.start.channel().equals(destination.channel())) { message(player,"Endpoint channels must match"); return; }
            List<SurfacePoint> targets = new ArrayList<>(session.points); targets.add(destination.point());
            Optional<SurfacePath> path = SurfacePathfinder.find(level,targets);
            if (path.isEmpty()) { message(player,"No surface route within search limits; add a waypoint"); return; }
            commit(player,session,anchor,startPort,port,path.get(),selected == -1);
        } catch (IllegalArgumentException exception) { message(player,"Invalid Antline port or edit: " + exception.getMessage()); }
    }

    private void commit(ServerPlayer player, AntlinePlacementSession session, Anchor target, int startPort, int port, SurfacePath path, boolean automatic) {
        AntlineNode destination = target.node();
        if (!SurfacePathfinder.validate(level,path) || !endpointAvailable(session.start) || !endpointAvailable(destination)) {
            cancel(player,"Surface or endpoint changed; start again"); return;
        }
        validatePort(session.start,startPort);
        validatePort(destination,port);
        Map<UUID,List<AntlineNode>> splits = new LinkedHashMap<>();
        if (session.startSplit != null) splits.computeIfAbsent(session.startSplit,k -> new ArrayList<>()).add(session.start);
        if (target.split() != null) splits.computeIfAbsent(target.split(),k -> new ArrayList<>()).add(destination);
        // Validate every cut against the same graph revision before making any changes.
        for (var split : splits.entrySet()) for (AntlineNode node : split.getValue()) {
            AntlineEdge original = graph().edges().get(split.getKey());
            int index = original == null ? -1 : original.path().points().indexOf(node.point());
            if (index <= 0 || index >= original.path().points().size()-1) throw new IllegalArgumentException("Junction changed");
        }
        for (var split : splits.entrySet()) graph().splitEdge(split.getKey(),split.getValue());
        graph().connect(session.start,destination,new AntlineEdge(UUID.randomUUID(),session.start.id(),startPort,
                destination.id(),port,session.start.channel(),path,AntlineStyle.DEFAULT,session.startAutomatic,automatic));
        AntlineData.get(level).setDirty();
        updateSignals(); cancel(player,"Antline placed"); synchronize(player);
    }

    private record Anchor(AntlineNode node, UUID split) {}
    private int selectPort(AntlineNode node, int requested, AntlineNode.Role preferred) {
        return AntlineConnections.select(graph(),node,requested,preferred,p -> node.endpoint() == null || AntlineEndpointResolver.supports(level,node.endpoint(),p));
    }
    private void validatePort(AntlineNode node, int port) {
        selectPort(node,port,AntlineNode.Role.PASSIVE);
    }
    private Anchor node(SurfacePoint point, boolean independent) {
        if (!independent) for (AntlineNode n : graph().nodes().values()) if (n.point().equals(point)) return new Anchor(n,null);
        AntlineEndpointRef ref = AntlineEndpointResolver.reference(level,point);
        AntlineNode.Kind kind = ref == null ? AntlineNode.Kind.JUNCTION : AntlineNode.Kind.ENDPOINT;
        String channel = "aperture_innovations:default"; UUID split = null;
        if (!independent && ref == null) for (AntlineEdge e : graph().edges().values()) {
            int index = e.path().points().indexOf(point);
            if (index > 0 && index < e.path().points().size()-1) { split = e.id(); channel = e.channel(); break; }
        }
        return new Anchor(new AntlineNode(UUID.randomUUID(),point,kind,AntlineNode.ports(kind),channel,1,false,ref),split);
    }
    private boolean reachable(ServerPlayer player, SurfacePoint point) {
        return player.getEyePosition().distanceTo(point.position()) <= player.blockInteractionRange()+.75 && level.hasChunkAt(point.support()) && level.mayInteract(player,point.support());
    }
    private void preview(ServerPlayer player, AntlinePlacementSession session, String message) {
        CompoundTag t = envelope("draft"); t.merge(session.savePreview()); send(player,t); message(player,message);
    }
    private void cancel(ServerPlayer player, String message) { sessions.remove(player.getUUID()); send(player,envelope("draft")); message(player,message); }
    private void message(ServerPlayer player, String text) { player.displayClientMessage(Component.literal(text),true); }
    private void configure(ServerPlayer player, CompoundTag request, boolean delete) {
        if (request.getLong("revision") != graph().revision() || !request.hasUUID("target")) { synchronize(player); message(player,"Antline changed; reopen configuration"); return; }
        UUID id = request.getUUID("target"); boolean node = request.getBoolean("node");
        AntlineNode n = graph().nodes().get(id); AntlineEdge e = graph().edges().get(id);
        if (node ? n == null || !reachable(player,n.point()) : e == null || e.path().points().stream().noneMatch(p -> reachable(player,p))) return;
        if (delete) {
            if (node) { message(player,"Aim between nodes to delete an edge"); return; }
            graph().removeEdge(id);
        } else {
            try {
                AntlineGraphConfiguration config = new AntlineGraphConfiguration(node ? n : null,node ? null : e);
                config.apply(request.getCompound("properties"),level.registryAccess());
                if (node) {
                    Map<UUID,Integer> assignments = new LinkedHashMap<>();
                    for (Tag tag : request.getCompound("properties").getList("connections",Tag.TAG_COMPOUND)) {
                        CompoundTag entry = (CompoundTag)tag;
                        assignments.put(entry.getUUID("edge"),entry.getInt("port"));
                    }
                    for (int port : assignments.values()) validatePort(config.node(),port);
                    graph().configureNode(config.node(),assignments);
                } else graph().replaceEdge(config.edge());
            } catch (IllegalArgumentException exception) { message(player,"Invalid Antline configuration: " + exception.getMessage()); return; }
        }
        AntlineData.get(level).setDirty(); updateSignals(); synchronize(player);
    }
    private void configureSurface(ServerPlayer player, CompoundTag request) {
        BlockPos pos = BlockPos.of(request.getLong("position"));
        if (!level.hasChunkAt(pos) || !level.mayInteract(player,pos) || player.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) > player.blockInteractionRange()+1) return;
        var entity = world.getBlockEntity(pos);
        if (!(entity instanceof net.mistersecret312.aperture_innovations.block_entities.AntlineSurfaceBlockEntity) && !(entity instanceof IAntlineSurfaceComponent)) return;
        var component = entity instanceof net.mistersecret312.aperture_innovations.block_entities.AntlineSurfaceBlockEntity holder
                ? holder.component(request.getString("port")) : net.mistersecret312.aperture_innovations.items.AntlineSurfaceItem.legacyComponent(level,pos);
        if (component == null || !component.port.equals(request.getString("port"))) return;
        try {
            var edited = AntlineSurfaceComponent.load(component.save());
            AntlineGraphConfiguration.apply(edited,request.getCompound("properties"),level.registryAccess());
            // Validate before migrating a legacy block or changing any live configuration.
            var holder = net.mistersecret312.aperture_innovations.items.AntlineSurfaceItem.holder(level,pos);
            holder.configure(edited);
            delivered.keySet().removeIf(ref -> ref.position().equals(pos) && ref.port().equals(component.port));
            holder.changed(); updateSignals();
        } catch (IllegalArgumentException exception) { message(player,"Invalid component configuration: "+exception.getMessage()); }
    }
}
