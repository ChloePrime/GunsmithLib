package mod.chloeprime.gunsmithlib.mixin.common.tacz;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.tacz.guns.entity.shooter.LivingEntityAim;
import mod.chloeprime.gunsmithlib.api.common.GunAttributes;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LivingEntityAim.class, remap = false)
public abstract class MixinLivingEntityAim {
    @ModifyExpressionValue(
            method = "tickAimingProgress",
            at = @At(value = "INVOKE", target = "Lcom/tacz/guns/resource/pojo/data/gun/GunData;getAimTime()F"))
    private float overrideAimTime(float original) {
        return (float) (original / shooter.getAttributeValue(GunAttributes.ADS_SPEED.get()));
    }

    @ModifyExpressionValue(
            method = "tickAimingProgress",
            at = @At(value = "INVOKE", target = "Lcom/tacz/guns/resource/modifier/AttachmentCacheProperty;getCache(Ljava/lang/String;)Ljava/lang/Object;"))
    @SuppressWarnings("unchecked")
    private <T> T overrideAimTime(T original) {
        if (!(original instanceof Float aimTime)) {
            return original;
        }
        return (T) Float.valueOf((float) (aimTime / shooter.getAttributeValue(GunAttributes.ADS_SPEED.get())));
    }

    @Shadow @Final private LivingEntity shooter;
}
