package mod.chloeprime.gunsmithlib.mixin.client.tacz;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.tacz.guns.client.gameplay.LocalPlayerAim;
import mod.chloeprime.gunsmithlib.api.common.GunAttributes;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LocalPlayerAim.class, remap = false)
public class MixinLocalPlayerAim {
    @ModifyExpressionValue(
            method = "getAlphaProgress",
            at = @At(value = "INVOKE", target = "Lcom/tacz/guns/resource/pojo/data/gun/GunData;getAimTime()F"))
    private float overrideAimTime(float original) {
        return (float) (original / player.getAttributeValue(GunAttributes.ADS_SPEED.get()));
    }

    @ModifyExpressionValue(
            method = "getAlphaProgress",
            at = @At(value = "INVOKE", target = "Lcom/tacz/guns/resource/modifier/AttachmentCacheProperty;getCache(Ljava/lang/String;)Ljava/lang/Object;"))
    @SuppressWarnings("unchecked")
    private <T> T overrideAimTime(T original) {
        if (!(original instanceof Float aimTime)) {
            return original;
        }
        return (T) Float.valueOf((float) (aimTime / player.getAttributeValue(GunAttributes.ADS_SPEED.get())));
    }

    @Shadow @Final private LocalPlayer player;
}
