package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.client.antline.AntlineMeshBuilder;
import net.mistersecret312.aperture_innovations.client.antline.AntlineMeshBuilder.*;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AntlineMeshBuilderTest
{
    private SurfacePoint p(BlockPos block, Direction face, int u, int v) { return new SurfacePoint(block,face,u,v); }
    private SurfacePoint top(int u, int v) { return p(BlockPos.ZERO,Direction.UP,u,v); }
    private List<Dot> dots(SurfacePath path) { return AntlineMeshBuilder.build(path).stream().flatMap(b -> b.dots().stream()).toList(); }
    private List<Vertex> vertices(Dot dot) { return List.of(dot.a(),dot.b(),dot.c(),dot.d()); }
    private Set<Vec3> positions(Dot dot) { return new HashSet<>(vertices(dot).stream().map(Vertex::position).toList()); }

    @Test void quadsAreCroppedToEveryFaceAndRetainOutwardWinding() {
        for (Direction face : Direction.values()) for (int u : List.of(0,8,16)) for (int v : List.of(0,8,16)) {
            SurfacePoint point=p(new BlockPos(-17,5,31),face,u,v);
            Dot dot=dots(new SurfacePath(List.of(point,point))).getFirst();
            Vec3 origin=Vec3.atLowerCornerOf(point.support()), normal=Vec3.atLowerCornerOf(face.getNormal());
            for (Vertex vertex : vertices(dot)) {
                Vec3 local=vertex.position().subtract(origin);
                double localU=local.dot(Vec3.atLowerCornerOf(point.uAxis().getNormal()));
                double localV=local.dot(Vec3.atLowerCornerOf(point.vAxis().getNormal()));
                assertTrue(localU>=-1e-9 && localU<=1+1e-9);
                assertTrue(localV>=-1e-9 && localV<=1+1e-9);
                double offset=vertex.position().subtract(point.position()).dot(normal);
                assertTrue(offset>=-1e-9 && offset<=AntlineMeshBuilder.NORMAL_OFFSET+1e-9);
                if (Math.abs(localU)<1e-9 || Math.abs(localU-1)<1e-9 || Math.abs(localV)<1e-9 || Math.abs(localV-1)<1e-9)
                    assertEquals(0,offset,1e-9);
                assertTrue(vertex.u()>=-1e-6 && vertex.u()<=1+1e-6);
                assertTrue(vertex.v()>=-1e-6 && vertex.v()<=1+1e-6);
            }
            Vec3 winding=dot.b().position().subtract(dot.a().position()).cross(dot.c().position().subtract(dot.a().position()));
            assertTrue(winding.dot(normal)>0);
        }
    }
    @Test void coplanarBorderKeepsBothHalfTexturesWithoutStretchingOrChangingToConnection() {
        SurfacePoint border=top(16,8), neighbor=p(new BlockPos(1,0,0),Direction.UP,0,8);
        List<Dot> mesh=dots(new SurfacePath(List.of(top(12,8),border,neighbor,p(new BlockPos(1,0,0),Direction.UP,4,8))));
        assertEquals(4,mesh.size());
        Dot left=mesh.get(1), right=mesh.get(2);
        assertEquals(Texture.RELAY,left.texture()); assertEquals(Texture.RELAY,right.texture());
        assertEquals(.5,vertices(left).stream().mapToDouble(Vertex::u).min().orElseThrow(),1e-6);
        assertEquals(1,vertices(left).stream().mapToDouble(Vertex::u).max().orElseThrow(),1e-6);
        assertEquals(0,vertices(right).stream().mapToDouble(Vertex::u).min().orElseThrow(),1e-6);
        assertEquals(.5,vertices(right).stream().mapToDouble(Vertex::u).max().orElseThrow(),1e-6);
        Set<Vec3> shared=positions(left); shared.retainAll(positions(right)); assertEquals(2,shared.size());
    }
    @Test void innerAndOuterCornerHalvesMeetExactlyOnTheCrease() {
        SurfacePoint border=top(16,8);
        for (SurfacePoint side : List.of(p(BlockPos.ZERO,Direction.EAST,8,16),p(new BlockPos(1,1,0),Direction.WEST,8,0))) {
            SurfacePoint end=p(side.support(),side.face(),8,side.v()==0 ? 4 : 12);
            List<Dot> mesh=dots(new SurfacePath(List.of(top(12,8),border,side,end)));
            Dot top=mesh.get(1), wall=mesh.get(2);
            assertEquals(Texture.CONNECTION,top.texture()); assertEquals(Texture.CONNECTION,wall.texture());
            Set<Vec3> shared=positions(top); shared.retainAll(positions(wall)); assertEquals(2,shared.size());
            for (Vec3 vertex : shared) { assertEquals(1,vertex.x,1e-9); assertEquals(1,vertex.y,1e-9); }
            assertEquals(.5,vertices(wall).stream().mapToDouble(Vertex::v).max().orElseThrow()
                    -vertices(wall).stream().mapToDouble(Vertex::v).min().orElseThrow(),1e-6);
        }
    }
    @Test void bendsAndReversalsUseConnectionWhileStraightRunsUseRelay() {
        SurfacePath turn=new SurfacePath(List.of(top(4,8),top(8,8),top(8,12)));
        List<Dot> mesh=dots(turn);
        assertEquals(List.of(Texture.RELAY,Texture.CONNECTION,Texture.RELAY),mesh.stream().map(Dot::texture).toList());
        SurfacePath straight=new SurfacePath(List.of(top(4,8),top(8,8),top(12,8)));
        assertTrue(dots(straight).stream().allMatch(d -> d.texture()==Texture.RELAY));
        assertEquals(Texture.CONNECTION,dots(new SurfacePath(List.of(top(4,8),top(8,8),top(4,8)))).get(1).texture());
    }
    @Test void splitTurnsBranchesAndCrossingsUseConnectionWithoutMarkingStraightJoins() {
        SurfacePoint center=top(8,8);
        SurfacePath west=new SurfacePath(List.of(top(4,8),center)), east=new SurfacePath(List.of(center,top(12,8)));
        SurfacePath north=new SurfacePath(List.of(center,top(8,4))), south=new SurfacePath(List.of(center,top(8,12)));
        assertFalse(AntlineMeshBuilder.connectionPoints(List.of(west,east)).contains(center.position()));
        assertTrue(AntlineMeshBuilder.connectionPoints(List.of(west,north)).contains(center.position()));
        assertTrue(AntlineMeshBuilder.connectionPoints(List.of(west,east,north)).contains(center.position()));
        assertTrue(AntlineMeshBuilder.connectionPoints(List.of(west,east,north,south)).contains(center.position()));
        SurfacePath across=new SurfacePath(List.of(top(4,8),center,top(12,8)));
        SurfacePath crossing=new SurfacePath(List.of(top(8,4),center,top(8,12)));
        assertTrue(AntlineMeshBuilder.connectionPoints(List.of(across,crossing)).contains(center.position()));
        assertFalse(AntlineMeshBuilder.connectionPoints(List.of(across)).contains(center.position()));
    }
    @Test void bothTextureFamiliesResolveAllActivityAndColorVariants() {
        for (Texture texture : Texture.values()) {
            String prefix="textures/antline/antline_"+texture.name().toLowerCase(Locale.ROOT)+"_";
            assertEquals(prefix+"inactive.png",texture.location(false,false).getPath());
            assertEquals(prefix+"active.png",texture.location(true,false).getPath());
            assertEquals(prefix+"generic.png",texture.location(false,true).getPath());
            assertEquals(texture.location(false,true),texture.location(true,true));
        }
    }
}
