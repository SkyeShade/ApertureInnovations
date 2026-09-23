package net.mistersecret312.aperture_innovations.antline;

import net.mistersecret312.aperture_innovations.data.antline.graph.AntlineNode;

/** Semantic labels are based on roles, even for imported nodes with nonstandard indices. */
public final class AntlinePortNames {
    public static String label(AntlineNode node, AntlineNode.Port port) {
        if (port.role() == AntlineNode.Role.OUTPUT) return "Output";
        if (port.role() == AntlineNode.Role.INPUT) {
            if (node.kind() == AntlineNode.Kind.ENDPOINT) return "Trigger";
            int ordinal = node.ports().stream().filter(p -> p.role() == AntlineNode.Role.INPUT).toList().indexOf(port);
            return "Input " + (char)('A'+ordinal);
        }
        if (node.kind() == AntlineNode.Kind.CROSSOVER) return "Lane " + (char)('A'+port.group());
        return "Automatic";
    }
}
