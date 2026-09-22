package net.mistersecret312.aperture_innovations.antline;

import java.util.List;

/** Device contract independent of saved graph structure. Inputs are delivered only after settling. */
public interface IAntlineConnectable
{
    record Port(String name, boolean source, boolean sink) {}
    default List<Port> antlinePorts() { return List.of(new Port("signal", true, true)); }
    default int sampleAntline(String port) { return 0; }
    void acceptAntline(String port, int strength);
}
