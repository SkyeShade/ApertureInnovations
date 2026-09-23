package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;

/** Passive components are collapsed once. Gate work is iterative and endpoint delivery is staged. */
public final class AntlineSignalEngine
{
    public record Address(UUID node, int port) {}
    public record Result(Map<Address,Integer> ports, Map<UUID,Integer> edges, Set<UUID> faults) {}
    private record Group(UUID node, int group) {}
    private record Gate(AntlineNode node, List<Integer> inputs, int output) {}
    private final Map<Address,Integer> components = new HashMap<>();
    private final Map<UUID,Integer> edges = new HashMap<>();
    private final List<Gate> gates = new ArrayList<>();
    private final Map<Integer,List<Integer>> dependents = new HashMap<>();
    private final Set<Integer> faults = new HashSet<>();
    private final Map<Integer,List<Integer>> statefulDependencies = new HashMap<>();
    private int count;

    public AntlineSignalEngine(AntlineGraph graph, Set<UUID> unavailable) {
        Map<Group,Set<Group>> adjacency = new LinkedHashMap<>();
        Map<Address,Group> groups = new HashMap<>();
        Set<Address> connected = new HashSet<>();
        for (AntlineNode n : graph.nodes().values()) for (AntlineNode.Port p : n.ports()) {
            Group group = new Group(n.id(),p.group()); groups.put(new Address(n.id(),p.index()),group);
            adjacency.computeIfAbsent(group,k -> new LinkedHashSet<>());
        }
        for (AntlineEdge e : graph.edges().values()) {
            AntlineNode a = graph.nodes().get(e.from()), b = graph.nodes().get(e.to());
            Address aa = new Address(a.id(),e.fromPort()), bb = new Address(b.id(),e.toPort());
            connected.add(aa); connected.add(bb);
            if (unavailable.contains(e.id()) || !a.channel().equals(e.channel()) || !b.channel().equals(e.channel())) continue;
            Group ga = groups.get(aa), gb = groups.get(bb);
            adjacency.get(ga).add(gb); adjacency.get(gb).add(ga);
        }
        Map<Group,Integer> ids = new HashMap<>();
        for (Group start : adjacency.keySet()) {
            if (ids.containsKey(start)) continue;
            int id = count++; ArrayDeque<Group> queue = new ArrayDeque<>(); queue.add(start); ids.put(start,id);
            while (!queue.isEmpty()) for (Group next : adjacency.get(queue.remove())) if (ids.putIfAbsent(next,id) == null) queue.add(next);
        }
        groups.forEach((a,g) -> components.put(a,ids.get(g)));
        for (AntlineEdge e : graph.edges().values()) if (!unavailable.contains(e.id())
                && graph.nodes().get(e.from()).channel().equals(e.channel()) && graph.nodes().get(e.to()).channel().equals(e.channel()))
            edges.put(e.id(),components.get(new Address(e.from(),e.fromPort())));
        for (AntlineNode n : graph.nodes().values()) if (n.gate()) {
            List<Integer> inputs = n.ports().stream().filter(p -> p.role() == AntlineNode.Role.INPUT && connected.contains(new Address(n.id(),p.index())))
                    .map(p -> components.get(new Address(n.id(),p.index()))).toList();
            int output = components.get(new Address(n.id(),n.outputPort()));
            int index = gates.size(); gates.add(new Gate(n,inputs,output));
            for (int input : inputs) dependents.computeIfAbsent(input,k -> new ArrayList<>()).add(index);
        }
        for (AntlineNode node : graph.nodes().values()) if (node.kind() == AntlineNode.Kind.ENDPOINT) {
            int input = components.get(new Address(node.id(),node.inputPort())), output = components.get(new Address(node.id(),node.outputPort()));
            statefulDependencies.computeIfAbsent(input,k -> new ArrayList<>()).add(output);
        }
        Map<AntlineEndpointRef.DeviceAddress,List<AntlineNode>> aliases = new HashMap<>();
        for (AntlineNode node : graph.nodes().values()) if (node.endpoint()!=null)
            aliases.computeIfAbsent(node.endpoint().deviceAddress(),k -> new ArrayList<>()).add(node);
        // Independent graph anchors cannot disguise feedback through the same physical device port.
        for (List<AntlineNode> group : aliases.values()) for (AntlineNode input : group) for (AntlineNode output : group) {
            if (input.id().equals(output.id())) continue;
            statefulDependencies.computeIfAbsent(components.get(new Address(input.id(),input.inputPort())),k -> new ArrayList<>())
                    .add(components.get(new Address(output.id(),output.outputPort())));
        }
        // Reject stateful feedback as well as non-monotone combinational feedback; no tick oscillator is created accidentally.
        for (var entry : statefulDependencies.entrySet()) for (int output : entry.getValue()) {
            if (reachable(output).contains(entry.getKey())) {
                for (int c : reachable(output)) if (reachable(c).contains(output)) faults.add(c);
            }
        }
        // A non-monotone gate in a directed cycle can oscillate, even if a particular input happens to mask it.
        for (Gate gate : gates) if (gate.node().inverted() || gate.node().kind() == AntlineNode.Kind.XOR) {
            Set<Integer> reachable = reachable(gate.output());
            if (gate.inputs().stream().anyMatch(reachable::contains)) {
                for (int component : reachable) if (reachable(component).contains(gate.output())) faults.add(component);
            }
        }
    }

    private Set<Integer> reachable(int start) {
        Set<Integer> seen = new HashSet<>(); ArrayDeque<Integer> queue = new ArrayDeque<>(); queue.add(start); seen.add(start);
        while (!queue.isEmpty()) {
            int component = queue.remove();
            for (int g : dependents.getOrDefault(component,List.of())) {
                int next = gates.get(g).output(); if (seen.add(next)) queue.add(next);
            }
            for (int next : statefulDependencies.getOrDefault(component,List.of())) if (seen.add(next)) queue.add(next);
        }
        return seen;
    }

    public Result settle(Map<Address,Integer> sources) {
        int[] values = new int[count], sourceValues = new int[count], outputs = new int[gates.size()];
        sources.forEach((address,value) -> { Integer c = components.get(address); if (c != null && !faults.contains(c)) sourceValues[c] = Math.max(sourceValues[c],Math.clamp(value,0,15)); });
        System.arraycopy(sourceValues,0,values,0,count);
        Map<Integer,List<Integer>> drivers = new HashMap<>();
        ArrayDeque<Integer> queue = new ArrayDeque<>(); Set<Integer> queued = new HashSet<>();
        for (int i = 0; i < gates.size(); i++) { drivers.computeIfAbsent(gates.get(i).output(),k -> new ArrayList<>()).add(i); queue.add(i); queued.add(i); }
        int budget = Math.max(256,(count + gates.size()) * 64);
        while (!queue.isEmpty() && budget-- > 0) {
            int index = queue.remove(); queued.remove(index); Gate gate = gates.get(index);
            if (faults.contains(gate.output())) continue;
            List<Integer> inputs = gate.inputs().stream().map(c -> values[c]).toList();
            outputs[index] = evaluate(gate.node().kind(),inputs,gate.node().threshold(),gate.node().inverted());
            int value = sourceValues[gate.output()];
            for (int driver : drivers.get(gate.output())) value = Math.max(value,outputs[driver]);
            if (values[gate.output()] != value) {
                values[gate.output()] = value;
                for (int dependent : dependents.getOrDefault(gate.output(),List.of())) if (queued.add(dependent)) queue.add(dependent);
            }
        }
        Set<Integer> failed = new HashSet<>(faults);
        if (!queue.isEmpty()) { for (int i = 0; i < count; i++) failed.add(i); Arrays.fill(values,0); }
        Map<Address,Integer> portValues = new HashMap<>(); components.forEach((a,c) -> portValues.put(a,failed.contains(c) ? 0 : values[c]));
        Map<UUID,Integer> edgeValues = new HashMap<>(); Set<UUID> badEdges = new HashSet<>();
        edges.forEach((id,c) -> { edgeValues.put(id,failed.contains(c) ? 0 : values[c]); if (failed.contains(c)) badEdges.add(id); });
        return new Result(Map.copyOf(portValues),Map.copyOf(edgeValues),Set.copyOf(badEdges));
    }

    public static int evaluate(AntlineNode.Kind kind, List<Integer> inputs, int threshold, boolean inverted) {
        int max = inputs.stream().mapToInt(Integer::intValue).max().orElse(0);
        int min = inputs.stream().mapToInt(Integer::intValue).min().orElse(0);
        long active = inputs.stream().filter(i -> i > 0).count();
        int value = switch (kind) {
            case AND -> min;
            case XOR -> active % 2 == 1 ? max : 0;
            case THRESHOLD -> max >= threshold ? 15 : 0;
            default -> max;
        };
        return inverted ? 15-value : value;
    }
}
