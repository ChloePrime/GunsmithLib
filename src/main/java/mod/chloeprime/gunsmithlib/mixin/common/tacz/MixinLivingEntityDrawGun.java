package mod.chloeprime.gunsmithlib.mixin.common.tacz;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.tacz.guns.entity.shooter.LivingEntityDrawGun;
import com.tacz.guns.entity.shooter.ShooterDataHolder;
import mod.chloeprime.gunsmithlib.common.internal.ErgonomicsAdapter;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LivingEntityDrawGun.class, remap = false)
public class MixinLivingEntityDrawGun {
    private @Unique double gunsmith$drawSpeed = 1;

    // 拔枪被打断时 SBM 仍会完整收枪。已在收枪时，TaCZ 会跳过这两个分支，保留原来的结束时间。
    @ModifyExpressionValue(
            method = "draw",
            at = @At(
                    value = "FIELD",
                    target = "Lcom/tacz/guns/entity/shooter/ShooterDataHolder;currentPutAwayTimeS:F",
                    opcode = Opcodes.GETFIELD,
                    ordinal = 0))
    private float scalePutAwayTimeForElapsedCheck(float original) {
        return 0.0F;
    }

    @ModifyExpressionValue(
            method = "draw",
            at = @At(
                    value = "FIELD",
                    target = "Lcom/tacz/guns/entity/shooter/ShooterDataHolder;currentPutAwayTimeS:F",
                    opcode = Opcodes.GETFIELD,
                    ordinal = 1))
    private float scalePutAwayTimeForDrawTimestamp(float original) {
        if (original <= 0) {
            // 空手切枪时 SBM 要等到下一客户端 tick 才建立新实例。
            if (shooter instanceof Player && ErgonomicsAdapter.getRawDrawTimeMillis(shooter.getMainHandItem()) > 0) {
                return 0.05F;
            }
            return original;
        }
        // TaCZ 的供应器读取原槽位。同槽换物、丢枪或主副手交换后，该槽位已经不是原来的枪。
        var previous = data.currentGunItem == null ? ItemStack.EMPTY : data.currentGunItem.get();
        var speed = previous.isEmpty() || previous == shooter.getMainHandItem()
                ? gunsmith$drawSpeed
                : ErgonomicsAdapter.serverSpeedFor(shooter, previous);
        if (!(shooter instanceof Player)) {
            return (float) (original / speed);
        }
        // 与 SBM 一样先截取整毫秒，再按 tick 检查过渡结束，另计一 tick 的启动延迟。
        var millis = (long) ((long) (original * 1000) / speed);
        var ticks = (millis + 49) / 50;
        return (ticks + 1) * 0.05F;
    }

    // 每次改选都更新最终目标的倍率。冷却期间不再随装备同步或属性变化反复重算。
    @Inject(method = "draw", at = @At("TAIL"))
    private void onDraw(CallbackInfo ci) {
        gunsmith$drawSpeed = data.currentGunId == null || data.currentGunItem == null ? 1
                : ErgonomicsAdapter.serverSpeedFor(shooter, data.currentGunItem.get());
    }

    // 在 TaCZ 扣除已过时间和 5ms 容差之前缩放，保留它对无效枪械的返回值。
    @ModifyExpressionValue(
            method = "/^lambda\\$getDrawCoolDown\\$\\d+/",
            at = @At(value = "INVOKE", target = "Lcom/tacz/guns/resource/pojo/data/gun/GunData;getDrawTime()F"))
    private float scaleDrawTime(float original) {
        return (float) (original / gunsmith$drawSpeed);
    }

    @Shadow @Final private LivingEntity shooter;
    @Shadow @Final private ShooterDataHolder data;
}
