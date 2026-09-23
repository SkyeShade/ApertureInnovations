package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import net.minecraft.core.*;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AntlineAttachmentsTest {
    @Test void eachOccupiedCellResolvesWithoutRotationOrCenterSnapping() {
        for(var kind:AntlineSurfaceComponent.Kind.values()) for(var face:Direction.values()) for(var up:Direction.values()) {
            if(up.getAxis()==face.getAxis()) continue;
            for(int col=0;col<3;col++) for(int row=0;row<3;row++) {
                var c=new AntlineSurfaceComponent("signal",kind,SurfaceGrid.square(BlockPos.ZERO,face,col,row,2),up);
                assertEquals(4,c.attachments().size());
                for(var point:c.attachments()) {
                    assertEquals(point,c.attachment(point.position()));
                    assertEquals(point,AntlineSurfaceComponent.load(c.save()).attachment(point.position()));
                    assertTrue(point.centered()); assertNotEquals(c.center(),point);
                    var rotated=c.relocated(c.footprint,up.getOpposite());
                    assertEquals(point,c.movedAttachment(point,rotated));
                    var moved=c.relocated(SurfaceGrid.square(BlockPos.ZERO,face,2-col,2-row,2),up);
                    var target=c.movedAttachment(point,moved);
                    assertTrue(moved.attachments().contains(target));
                    assertEquals(point.u()-c.footprint.origin().u(),target.u()-moved.footprint.origin().u());
                    assertEquals(point.v()-c.footprint.origin().v(),target.v()-moved.footprint.origin().v());
                }
            }
        }
    }
    @Test void physicalAttachmentsShareOnePortAndRejectOutsideCells() {
        var footprint=SurfaceGrid.square(BlockPos.ZERO,Direction.NORTH,1,1,2);
        IAntlineConnectable device=new IAntlineConnectable() {
            public List<SurfacePoint> antlineAttachments(BlockPos pos,String port) { return footprint.points(); }
            public void acceptAntline(String port,int strength) {}
        };
        assertEquals(1,device.antlinePorts().size());
        for(var point:footprint.points()) {
            assertEquals("signal",device.antlinePortsAt(BlockPos.ZERO,point).getFirst().name());
            assertEquals(point,device.antlineAnchor(BlockPos.ZERO,"signal",point));
        }
        assertTrue(device.antlinePortsAt(BlockPos.ZERO,new SurfacePoint(BlockPos.ZERO,Direction.NORTH,2,2)).isEmpty());
        assertTrue(footprint.contains(device.antlineAnchor(BlockPos.ZERO,"signal",footprint.center())));
    }
}
