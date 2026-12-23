package de.squizyy.mixin;

import de.squizyy.Trusted;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Logo im Namensschild über dem Kopf. */
@Mixin(Player.class)
public class PlayerMixin {
    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
    private void squizyy$badge(CallbackInfoReturnable<Component> cir) {
        Player player = (Player) (Object) this;
        if (player.level().isClientSide() && Trusted.is(player.getGameProfile().name()))
            cir.setReturnValue(Trusted.badge(player.getGameProfile().name(), cir.getReturnValue()));
    }
}
