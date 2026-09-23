package net.mistersecret312.aperture_innovations.antline;

import java.util.*;
import static net.mistersecret312.aperture_innovations.antline.AntlineConfigurationProperties.*;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import net.mistersecret312.aperture_innovations.init.MultiToolConfigTypeInit;
import net.mistersecret312.aperture_innovations.multitool.*;

/** Detached edit buffer used by the existing MultiTool framework on both sides. */
public final class AntlineGraphConfiguration implements IHaveConfiguration
{
    private final AntlineNode originalNode;
    private final AntlineEdge originalEdge;
    private AntlineNode.Kind kind;
    private AntlineRedstoneRole redstoneRole = AntlineRedstoneRole.NONE;
    private String channel;
    private int threshold = 1, idle, active, alpha;
    private boolean inverted, defaults;
    public AntlineGraphConfiguration(AntlineNode node, AntlineEdge edge) {
        originalNode = node; originalEdge = edge;
        if (node != null) { redstoneRole = node.redstoneRole(); kind = node.kind(); channel = node.channel(); threshold = node.threshold(); inverted = node.inverted(); }
        else { channel = edge.channel(); AntlineStyle s = edge.style(); idle = s.idleColor(); active = s.activeColor(); alpha = s.alpha(); defaults = s.defaultColors(); }
    }
    public AntlineNode node() { return new AntlineNode(originalNode.id(),originalNode.point(),kind,kind == originalNode.kind() ? originalNode.ports() : AntlineNode.ports(kind),channel,threshold,inverted,originalNode.endpoint(),redstoneRole); }
    public AntlineEdge edge() { return new AntlineEdge(originalEdge.id(),originalEdge.from(),originalEdge.fromPort(),originalEdge.to(),originalEdge.toPort(),channel,originalEdge.path(),new AntlineStyle(idle,active,alpha,defaults),originalEdge.fromAutomatic(),originalEdge.toAutomatic()); }
    public List<ConfigurationProperty<?>> getConfigurationProperties(RegistryAccess access) {
        List<ConfigurationProperty<?>> list = new ArrayList<>();
        list.add(new ConfigurationProperty<>("channel","antline","multi_tool.aperture_innovations.antline.channel",MultiToolConfigTypeInit.RESOURCE_LOCATION.get(),new InteractionType.TextField(64),v -> channel = v.toString(),() -> ResourceLocation.parse(channel)));
        if (originalNode != null) {
            list.add(choice("redstone_role",Arrays.stream(AntlineRedstoneRole.values()).map(Enum::name).toList(),v -> redstoneRole = AntlineRedstoneRole.valueOf(v),() -> redstoneRole.name()));
            if (originalNode.endpoint() == null) {
                List<String> kinds = Arrays.stream(AntlineNode.Kind.values()).filter(k -> k != AntlineNode.Kind.ENDPOINT).map(k -> "aperture_innovations:" + k.name().toLowerCase(Locale.ROOT)).toList();
                list.add(new ConfigurationProperty<>("junction","antline","multi_tool.aperture_innovations.antline.junction",MultiToolConfigTypeInit.RESOURCE_LOCATION.get(),new InteractionType.ListChoice(kinds,"aperture_innovations:" + kind.name().toLowerCase(Locale.ROOT)),v -> {
                    if (!kinds.contains(v.toString())) throw new IllegalArgumentException("Unknown junction");
                    kind = AntlineNode.Kind.valueOf(v.getPath().toUpperCase(Locale.ROOT));
                },() -> ResourceLocation.fromNamespaceAndPath("aperture_innovations",kind.name().toLowerCase(Locale.ROOT))));
                list.add(integer("threshold",v -> threshold = Math.clamp(v,1,15),() -> threshold));
                list.add(toggle("inverted",v -> inverted = v,() -> inverted));
            }
        } else {
            list.add(color("idle_color",v -> idle = v,() -> idle)); list.add(color("active_color",v -> active = v,() -> active));
            list.add(integer("alpha",v -> alpha = Math.clamp(v,0,255),() -> alpha));
            list.add(toggle("default_colors",v -> defaults = v,() -> defaults));
        }
        return list;
    }
    public void apply(CompoundTag tag, RegistryAccess access) {
        apply(this,tag,access);
    }
    public static void apply(IHaveConfiguration configuration, CompoundTag tag, RegistryAccess access) {
        for (ConfigurationProperty<?> p : configuration.getConfigurationProperties(access)) {
            if (!tag.contains(p.getName())) continue;
            Object old = p.get(); String name = p.getName();
            if (old instanceof Boolean) p.setUnsafe(tag.getBoolean(name));
            else if (old instanceof Integer) p.setUnsafe(tag.getInt(name));
            else if (old instanceof Color) p.setUnsafe(Color.fromInt(tag.getInt(name)));
            else if (old instanceof ResourceLocation) {
                if (tag.getString(name).length() > 64) throw new IllegalArgumentException("Oversized property");
                ResourceLocation value = ResourceLocation.tryParse(tag.getString(name));
                if (value == null) throw new IllegalArgumentException("Invalid resource name");
                p.setUnsafe(value);
            }
        }
    }
    public static CompoundTag encode(Map<String,Object> values) {
        CompoundTag t = new CompoundTag(); values.forEach((k,v) -> {
            if (v instanceof Boolean b) t.putBoolean(k,b);
            else if (v instanceof Integer i) t.putInt(k,i);
            else if (v instanceof Color c) t.putInt(k,c.packagedInt());
            else if (v instanceof ResourceLocation r) t.putString(k,r.toString());
        }); return t;
    }
}
