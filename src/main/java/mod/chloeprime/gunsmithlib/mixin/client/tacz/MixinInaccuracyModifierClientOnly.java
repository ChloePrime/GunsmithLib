package mod.chloeprime.gunsmithlib.mixin.client.tacz;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.tacz.guns.api.modifier.IAttachmentModifier;
import com.tacz.guns.resource.modifier.AttachmentCacheProperty;
import com.tacz.guns.resource.modifier.custom.InaccuracyModifier;
import com.tacz.guns.resource.pojo.data.gun.GunData;
import mod.chloeprime.gunsmithlib.api.common.GunAttributes;
import mod.chloeprime.gunsmithlib.common.util.GsHelper;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Map;

@Mixin(value = InaccuracyModifier.class, remap = false)
public class MixinInaccuracyModifierClientOnly {
    private @Unique ItemStack gunsmithlib$currentStack = ItemStack.EMPTY;

    @Inject(method = "getPropertyDiagramsData", at = @At("HEAD"))
    private void captureCurrentStack(ItemStack gunItem, GunData gunData, AttachmentCacheProperty cacheProperty, CallbackInfoReturnable<List<IAttachmentModifier.DiagramsData>> cir) {
        gunsmithlib$currentStack = gunItem;
    }

    @Inject(method = "getPropertyDiagramsData", at = @At("TAIL"))
    private void clearCapturedStack(ItemStack gunItem, GunData gunData, AttachmentCacheProperty cacheProperty, CallbackInfoReturnable<List<IAttachmentModifier.DiagramsData>> cir) {
        gunsmithlib$currentStack = ItemStack.EMPTY;
    }

    @Definition(id = "getCache", method = "Lcom/tacz/guns/resource/modifier/AttachmentCacheProperty;getCache(Ljava/lang/String;)Ljava/lang/Object;")
    @Definition(id = "Map", type = Map.class)
    @Definition(id = "get", method = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;")
    @Expression("((Map) ?.getCache(?)).get(?)")
    @ModifyExpressionValue(
            method = {"buildNormal", "buildAim"},
            at = @At(value = "MIXINEXTRAS:EXPRESSION"))
    @SuppressWarnings("unchecked")
    private <T> T diagScalesWithAttribute(T original) {
        if (!(original instanceof Float inaccuracy)) {
            return original;
        }
        double scale = GsHelper.evaluateItemAttribute(gunsmithlib$currentStack, GunAttributes.INACCURACY, 1);
        return (T) Float.valueOf((float) (inaccuracy * scale));
    }
}
