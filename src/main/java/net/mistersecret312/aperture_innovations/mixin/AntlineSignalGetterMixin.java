package net.mistersecret312.aperture_innovations.mixin;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.SignalGetter;
import net.mistersecret312.aperture_innovations.antline.AntlineService;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Graph wires have no block to implement getSignal on; expose their contacts at the vanilla query boundary. */
@Mixin(SignalGetter.class)
public interface AntlineSignalGetterMixin {
    @Inject(method = "getSignal", at = @At("RETURN"), cancellable = true)
    default void apertureAntlineSignal(BlockPos pos, Direction direction, CallbackInfoReturnable<Integer> result) {
        if ((Object)this instanceof ServerLevel level)
            result.setReturnValue(Math.max(result.getReturnValue(),AntlineService.redstoneSignal(level,pos,direction)));
    }
    @Inject(method = "getDirectSignal", at = @At("RETURN"), cancellable = true)
    default void apertureAntlineDirectSignal(BlockPos pos, Direction direction, CallbackInfoReturnable<Integer> result) {
        if ((Object)this instanceof ServerLevel level)
            result.setReturnValue(Math.max(result.getReturnValue(),AntlineService.directRedstoneSignal(level,pos,direction)));
    }
}
