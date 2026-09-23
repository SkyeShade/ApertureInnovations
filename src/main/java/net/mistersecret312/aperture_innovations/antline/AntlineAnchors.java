package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import java.util.stream.Stream;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;

/** Client preview and server placement use identical legacy-anchor snapping. */
public final class AntlineAnchors {
    public static SurfacePoint snap(SurfacePoint aim, Collection<AntlineNode> nodes, Collection<AntlineEdge> edges) {
        return Stream.concat(nodes.stream().map(AntlineNode::point),edges.stream().flatMap(e -> e.path().points().stream()))
                .filter(p -> p.support().equals(aim.support()) && p.face() == aim.face())
                .filter(p -> p.equals(aim) || p.legacy() && SurfacePoint.at(p.support(),p.face(),p.position()).equals(aim))
                .min(Comparator.comparingDouble((SurfacePoint p) -> p.position().distanceToSqr(aim.position()))
                        .thenComparingInt(SurfacePoint::u).thenComparingInt(SurfacePoint::v)).orElse(aim);
    }
}
