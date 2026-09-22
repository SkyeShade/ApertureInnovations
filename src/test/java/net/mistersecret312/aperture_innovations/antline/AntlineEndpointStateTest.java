package net.mistersecret312.aperture_innovations.antline;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AntlineEndpointStateTest
{
    @Test void toggleChangesOncePerStableRisingEdgeAndPersistsPreviousInput() {
        var state = new AntlineEndpointState.Checkmark(false,false,0);
        state=state.accept(15,true); assertTrue(state.latched());
        for (int i=0;i<100;i++) state=state.accept(15,true);
        assertEquals(15,state.output());
        var reloaded=new AntlineEndpointState.Checkmark(state.latched(),state.previousInput(),state.output());
        assertEquals(state,reloaded.accept(15,true));
        state=state.accept(0,true).accept(7,true); assertEquals(0,state.output());
    }
    @Test void momentaryPreservesAnalogInput() {
        var state=new AntlineEndpointState.Checkmark(false,false,0);
        assertEquals(6,state.accept(6,false).output()); assertEquals(0,state.accept(6,false).accept(0,false).output());
    }
    @Test void timerStartsExpiresAndDoesNotRestartFromHeldInput() {
        var state=new AntlineEndpointState.Timer(0,0,0,false,false).accept(9,100,40,true);
        assertEquals(140,state.deadline()); assertEquals(15,state.output(120,false)); assertEquals(4,state.output(120,true));
        assertEquals(140,state.accept(9,120,40,true).deadline());
        state=state.tick(140); assertFalse(state.running()); assertEquals(0,state.output(140,false));
        assertFalse(state.accept(9,141,40,true).running());
    }
    @Test void retriggerModesAndReloadPreserveAbsoluteDeadline() {
        var state=new AntlineEndpointState.Timer(0,0,0,false,false).accept(15,100,40,true).accept(0,110,40,true);
        assertEquals(140,state.accept(15,120,40,false).deadline());
        var restarted=state.accept(15,120,60,true); assertEquals(180,restarted.deadline());
        var reloaded=new AntlineEndpointState.Timer(restarted.started(),restarted.deadline(),restarted.captured(),restarted.running(),restarted.previousInput());
        assertEquals(0,reloaded.tick(500).output(500,false));
        assertEquals(60,restarted.duration());
    }
}
