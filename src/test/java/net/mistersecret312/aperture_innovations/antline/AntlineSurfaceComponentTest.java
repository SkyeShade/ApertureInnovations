package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.client.renderer.antline.AntlineComponentVisuals;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AntlineSurfaceComponentTest {
    @Test void placementTextureTopMatchesThePlayersViewOnFloorsCeilingsAndWalls() {
        for(Direction facing:Direction.Plane.HORIZONTAL) for(Direction normal:Direction.values()) {
            Direction up=AntlineSurfaceComponent.placementUp(normal,facing);
            assertNotEquals(normal.getAxis(),up.getAxis());
            assertEquals(normal==Direction.UP ? facing : normal==Direction.DOWN ? facing.getOpposite() : Direction.UP,up);
            if(normal.getAxis().isHorizontal()) {
                assertEquals(Direction.UP,AntlineSurfaceComponent.legacyUp(normal,Direction.DOWN));
                assertEquals(Direction.UP,AntlineSurfaceComponent.legacyUp(normal,Direction.UP));
            }
        }
    }
    @Test void configurationCopyAndReloadPreserveIdentityAndActivationHistory() {
        var component=component(AntlineSurfaceComponent.Kind.TIMER); component.mode=AntlineSurfaceComponent.Mode.TOGGLE; component.accept(15,100);
        var edited=AntlineSurfaceComponent.load(component.save()); edited.redstoneRole=AntlineRedstoneRole.OUTPUT; edited.duration=47; edited.idleColor=0x123456; edited.activeColor=0xffcc55; edited.defaultColors=false;
        component.copyConfiguration(edited);
        var restored=AntlineSurfaceComponent.load(component.save());
        assertEquals(component.port,restored.port); assertEquals(component.anchor(),restored.anchor()); assertEquals(47,restored.duration);
        assertEquals(AntlineRedstoneRole.OUTPUT,restored.redstoneRole); assertEquals(0x123456,restored.idleColor); assertEquals(0xffcc55,restored.activeColor); assertFalse(restored.defaultColors);
        restored.accept(15,101); assertEquals(15,restored.output(101));
        restored.accept(0,102); restored.accept(15,103); assertEquals(0,restored.output(103));
    }
    private AntlineSurfaceComponent component(AntlineSurfaceComponent.Kind kind) {
        return new AntlineSurfaceComponent("signal",kind,new SurfacePoint(BlockPos.ZERO,Direction.NORTH,6,10),Direction.UP);
    }
    @Test void timerAndCheckmarkShareFollowAndToggleTransitionsAcrossReload() {
        for(var kind:AntlineSurfaceComponent.Kind.values()) for(var mode:List.of(AntlineSurfaceComponent.Mode.FOLLOW,AntlineSurfaceComponent.Mode.TOGGLE)) {
            var c=component(kind); c.mode=mode;
            c.accept(15,0); assertEquals(15,c.output(0));
            c=AntlineSurfaceComponent.load(c.save());
            c.accept(15,1); assertEquals(15,c.output(1));
            c.accept(0,2); assertEquals(mode==AntlineSurfaceComponent.Mode.TOGGLE ? 15 : 0,c.output(2));
            c.accept(15,3); assertEquals(mode==AntlineSurfaceComponent.Mode.TOGGLE ? 0 : 15,c.output(3));
        }
    }
    @Test void timerKeepsDeadlineRetriggerAndDigitalOutputAcrossReload() {
        var c=component(AntlineSurfaceComponent.Kind.TIMER); c.duration=20;
        c.accept(8,100); assertEquals(15,c.output(110));
        c=AntlineSurfaceComponent.load(c.save()); assertEquals(15,c.output(119)); assertEquals(0,c.output(120));
        c.accept(0,121); c.accept(15,122); assertEquals(15,c.output(141)); assertEquals(0,c.output(142));
    }
    @Test void textureTopFollowsOrientationOnEveryFaceAndRotation() {
        for(Direction face:Direction.values()) for(Direction up:Direction.values()) {
            if(face.getAxis()==up.getAxis()) continue;
            var point=new SurfacePoint(new BlockPos(-4,7,2),face,6,10);
            var quad=AntlineComponentVisuals.quad(point,up,.23,.01);
            Vec3 top=quad.get(2).position().add(quad.get(3).position()).scale(.5);
            Vec3 bottom=quad.get(0).position().add(quad.get(1).position()).scale(.5);
            assertTrue(top.subtract(bottom).normalize().dot(Vec3.atLowerCornerOf(up.getNormal()))>.999);
            assertEquals(0,quad.get(2).v()); assertEquals(1,quad.get(0).v());
            assertEquals(AntlineComponentVisuals.checkmark(false).getPath().replace("off","on"),AntlineComponentVisuals.checkmark(true).getPath());
        }
    }
    @Test void boundsAreIndependentAtAdjacentGridAnchors() {
        for(Direction face:Direction.values()) {
            var a=new AntlineSurfaceComponent("a",AntlineSurfaceComponent.Kind.TIMER,SurfaceGrid.square(BlockPos.ZERO,face,0,0,2),Direction.UP);
            var b=new AntlineSurfaceComponent("b",AntlineSurfaceComponent.Kind.CHECKMARK,SurfaceGrid.square(BlockPos.ZERO,face,2,0,2),Direction.UP);
            assertFalse(a.bounds().intersects(b.bounds())); assertEquals(a.anchor(),AntlineSurfaceComponent.load(a.save()).anchor());
        }
    }
    @Test void explicitRedstoneRolesPersistAndMissingRolesAreInert() {
        var n=new AntlineNode(UUID.randomUUID(),new SurfacePoint(BlockPos.ZERO,Direction.UP,6,6),AntlineNode.Kind.JUNCTION,
                AntlineNode.ports(AntlineNode.Kind.JUNCTION),"aperture_innovations:default",1,false,null);
        for(var role:AntlineRedstoneRole.values()) assertEquals(role,AntlineNode.load(n.withRedstoneRole(role).save()).redstoneRole());
        var old=n.withRedstoneRole(AntlineRedstoneRole.INPUT).save(); old.remove("redstone_role");
        assertEquals(AntlineRedstoneRole.NONE,AntlineNode.load(old).redstoneRole());
    }
    @Test void obsoletePulseSettingIsIgnoredOnLoadAndNotSaved() {
        var tag=AntlineStyle.DEFAULT.save(); tag.putBoolean("pulse",true);
        assertEquals(AntlineStyle.DEFAULT,AntlineStyle.load(tag)); assertFalse(AntlineStyle.load(tag).save().contains("pulse"));
    }
    @Test void portNamesUseRolesInsteadOfSavedNumbers() {
        var node=new AntlineNode(UUID.randomUUID(),new SurfacePoint(BlockPos.ZERO,Direction.UP,6,6),AntlineNode.Kind.XOR,
                List.of(new AntlineNode.Port(2,2,AntlineNode.Role.INPUT),new AntlineNode.Port(0,0,AntlineNode.Role.INPUT),new AntlineNode.Port(1,1,AntlineNode.Role.OUTPUT)),"aperture_innovations:default",1,false,null);
        assertEquals("Input A",AntlinePortNames.label(node,node.port(2)));
        assertEquals("Input B",AntlinePortNames.label(node,node.port(0)));
        assertEquals("Output",AntlinePortNames.label(node,node.port(1)));
    }
}
