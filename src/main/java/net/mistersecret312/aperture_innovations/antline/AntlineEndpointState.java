package net.mistersecret312.aperture_innovations.antline;

/** Pure state transitions; called once for a settled input, never for intermediate gate work. */
public final class AntlineEndpointState
{
    public record Checkmark(boolean latched, boolean previousInput, int output) {
        public Checkmark accept(int strength, boolean toggle) {
            strength = Math.clamp(strength,0,15);
            boolean next = toggle && strength > 0 && !previousInput ? !latched : latched;
            return new Checkmark(next,strength > 0,toggle ? next ? 15 : 0 : strength);
        }
    }
    public record Timer(long started, long deadline, int captured, boolean running, boolean previousInput) {
        public Timer accept(int strength, long now, int duration, boolean retrigger) {
            boolean input = strength > 0;
            if (input && !previousInput && (!running || now >= deadline || retrigger))
                return new Timer(now,now + Math.clamp(duration,1,72000),Math.clamp(strength,0,15),true,true);
            return new Timer(started,deadline,captured,running,input);
        }
        public Timer tick(long now) { return running && now >= deadline ? new Timer(started,deadline,0,false,previousInput) : this; }
        public int duration() { return (int)Math.clamp(deadline-started,1,72000); }
        public float remaining(long now, float partial) { return running ? Math.clamp(deadline-now-partial,0,duration()) : duration(); }
        public int output(long now, boolean analog) {
            if (!running || now >= deadline) return 0;
            return analog ? (int)(captured * remaining(now,0)/duration()) : 15;
        }
    }
}
