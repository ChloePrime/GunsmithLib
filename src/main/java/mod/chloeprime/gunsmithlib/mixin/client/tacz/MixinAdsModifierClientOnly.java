package mod.chloeprime.gunsmithlib.mixin.client.tacz;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.tacz.guns.resource.modifier.custom.AdsModifier;
import mod.chloeprime.gunsmithlib.api.common.GunAttributes;
import mod.chloeprime.gunsmithlib.common.util.GsHelper;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = AdsModifier.class, remap = false)
public class MixinAdsModifierClientOnly {
    @ModifyExpressionValue(
            method = "getPropertyDiagramsData",
            at = @At(value = "INVOKE", target = "Lcom/tacz/guns/resource/modifier/AttachmentCacheProperty;getCache(Ljava/lang/String;)Ljava/lang/Object;"))
    @SuppressWarnings("unchecked")
    private <T> T diagScalesWithAttribute(T original, ItemStack gunItem) {
        if (!(original instanceof Float aimTime)) {
            return original;
        }
        double adsSpeed = GsHelper.evaluateItemAttribute(gunItem, GunAttributes.ADS_SPEED, 1);
        return (T) Float.valueOf((float) (aimTime / adsSpeed));
    }
}
