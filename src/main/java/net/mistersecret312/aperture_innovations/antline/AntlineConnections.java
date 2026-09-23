package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import java.util.function.Predicate;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;

/** Shared editor policy. Port roles belong to nodes; occupancy belongs to the graph. */
public final class AntlineConnections {
    private AntlineConnections() {}

    public static int select(AntlineGraph graph, AntlineNode node, int requested,
                             AntlineNode.Role preferred, Predicate<AntlineNode.Port> supported) {
        if (requested >= 0) {
            var port = node.port(requested);
            if (!supported.test(port)) throw new IllegalArgumentException("Endpoint does not support that port");
            return requested;
        }
        List<AntlineNode.Port> candidates = node.ports().stream().filter(supported)
                .filter(p -> p.role() == preferred || p.role() == AntlineNode.Role.PASSIVE)
                .sorted(Comparator.comparingInt(AntlineNode.Port::index)).toList();
        // A sink can be the first click too. Wire orientation is independent of drawing order.
        if (candidates.isEmpty()) candidates = node.ports().stream().filter(supported)
                .sorted(Comparator.comparingInt(AntlineNode.Port::index)).toList();
        for (var port : candidates) {
            if (port.role() != AntlineNode.Role.INPUT || !node.gate() || !occupied(graph,node.id(),port.index()))
                return port.index();
        }
        throw new IllegalArgumentException("No free compatible port; select an explicit port to share an input");
    }

    /** Finalize automatic roles after both endpoints are known; drawing order is not signal direction. */
    public static int matchStart(AntlineGraph graph,AntlineNode start,int port,boolean automatic,
                                 AntlineNode destination,int destinationPort,Predicate<AntlineNode.Port> supported) {
        var role=start.port(port).role();
        var targetRole=destination.port(destinationPort).role();
        if(automatic && role!=AntlineNode.Role.PASSIVE && role==targetRole) {
            var opposite=role==AntlineNode.Role.OUTPUT ? AntlineNode.Role.INPUT : AntlineNode.Role.OUTPUT;
            port=select(graph,start,-1,opposite,supported);
        }
        validate(start,port,destination,destinationPort);
        return port;
    }
    public static boolean occupied(AntlineGraph graph, UUID node, int port) {
        return graph.edges().values().stream().anyMatch(e -> e.from().equals(node) && e.fromPort() == port
                || e.to().equals(node) && e.toPort() == port);
    }

    public static void validate(AntlineNode from, int fromPort, AntlineNode to, int toPort) {
        var a = from.port(fromPort).role();
        var b = to.port(toPort).role();
        if (a != AntlineNode.Role.PASSIVE && a == b)
            throw new IllegalArgumentException("Connect an output to an input");
        if (!from.channel().equals(to.channel())) throw new IllegalArgumentException("Endpoint channels must match");
        if (from.id().equals(to.id()) && fromPort == toPort) throw new IllegalArgumentException("Same port");
    }
}
