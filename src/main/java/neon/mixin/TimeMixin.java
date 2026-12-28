package neon.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public class TimeMixin {
    @Inject(method = "handleSetTime", at = @At("TAIL"))
    private void neon$time(CallbackInfo ci) { neon.Hud.timePacket(); }
}
