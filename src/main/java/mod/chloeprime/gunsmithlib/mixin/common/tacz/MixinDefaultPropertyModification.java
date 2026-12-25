package mod.chloeprime.gunsmithlib.mixin.common.tacz;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.tacz.guns.api.GunProperties;
import com.tacz.guns.item.ModernKineticGunItem;
import com.tacz.guns.resource.index.CommonGunIndex;
import mod.chloeprime.gunsmithlib.api.common.GunAttributes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Objects;

@Mixin(value = ModernKineticGunItem.DefaultPropertyModification.class, remap = false)
public class MixinDefaultPropertyModification {
    @ModifyReturnValue(method = "modify", at = @At("TAIL"))
    @SuppressWarnings("unchecked")
    public <T> T modifyInaccuracy(
            T original,
            ItemStack gunItem, LivingEntity shooter, CommonGunIndex gunIndex,
            String id, T input
    ) {
        if (shooter == null) {
            return original;
        }
        if (!Objects.equals(id, GunProperties.INACCURACY.name()) || !(original instanceof Float inaccuracy)) {
            return original;
        }
        return (T) Float.valueOf((float) (inaccuracy * shooter.getAttributeValue(GunAttributes.INACCURACY.get())));
    }
}
