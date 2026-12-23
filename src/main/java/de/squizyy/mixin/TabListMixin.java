package de.squizyy.mixin;

import de.squizyy.Trusted;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Logo in der Tab-Liste. */
@Mixin(PlayerTabOverlay.class)
public class TabListMixin {
    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void squizyy$badge(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
        if (Trusted.is(info.getProfile().name())) cir.setReturnValue(Trusted.badge(info.getProfile().name(), cir.getReturnValue()));
    }
}
