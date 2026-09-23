package net.mistersecret312.aperture_innovations.antline;

import java.util.function.*;
import net.mistersecret312.aperture_innovations.init.MultiToolConfigTypeInit;
import net.mistersecret312.aperture_innovations.multitool.*;

/** Shared MultiTool controls for physical components and graph configuration, independent of a screen. */
public final class AntlineConfigurationProperties {
    public static ConfigurationProperty<net.minecraft.resources.ResourceLocation> choice(String name, java.util.List<String> values, Consumer<String> setter, Supplier<String> getter) {
        var options = values.stream().map(v -> "aperture_innovations:" + v.toLowerCase(java.util.Locale.ROOT)).toList();
        return new ConfigurationProperty<>(name,"antline","multi_tool.aperture_innovations.antline."+name,
                MultiToolConfigTypeInit.RESOURCE_LOCATION.get(),new InteractionType.ListChoice(options,options.get(values.indexOf(getter.get()))),
                v -> { if (!options.contains(v.toString())) throw new IllegalArgumentException("Unknown " + name); setter.accept(v.getPath().toUpperCase(java.util.Locale.ROOT)); },
                () -> net.minecraft.resources.ResourceLocation.parse("aperture_innovations:"+getter.get().toLowerCase(java.util.Locale.ROOT)));
    }
    public static ConfigurationProperty<Integer> integer(String name, Consumer<Integer> setter, Supplier<Integer> getter) {
        return new ConfigurationProperty<>(name,"antline","multi_tool.aperture_innovations.antline."+name,MultiToolConfigTypeInit.INT.get(),new InteractionType.NumberField(),setter,getter);
    }
    public static ConfigurationProperty<Boolean> toggle(String name, Consumer<Boolean> setter, Supplier<Boolean> getter) {
        return new ConfigurationProperty<>(name,"antline","multi_tool.aperture_innovations.antline."+name,MultiToolConfigTypeInit.BOOL.get(),new InteractionType.Toggle(),setter,getter);
    }
    public static ConfigurationProperty<Color> color(String name, Consumer<Integer> setter, Supplier<Integer> getter) {
        return new ConfigurationProperty<>(name,"color","multi_tool.aperture_innovations.antline."+name,MultiToolConfigTypeInit.COLOR.get(),new InteractionType.RGBColorPicker(),v -> setter.accept(v.packagedInt()),() -> Color.fromInt(getter.get()));
    }
}
