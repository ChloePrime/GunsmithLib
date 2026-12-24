package mod.chloeprime.gunsmithlib.mixin.common.tacz;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.tacz.guns.entity.shooter.LivingEntityDrawGun;
import com.tacz.guns.entity.shooter.ShooterDataHolder;
import com.tacz.guns.util.time.GunTime;
import mod.chloeprime.gunsmithlib.api.util.GunInfo;
import mod.chloeprime.gunsmithlib.api.util.Gunsmith;
import mod.chloeprime.gunsmithlib.common.internal.ErgonomicsAdapter;
import net.minecraft.world.entity.LivingEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LivingEntityDrawGun.class, remap = false)
public class MixinLivingEntityDrawGun {
    /**
     * 原版在“上一把枪尚未持满它的收枪时长”时，会用已经过去的时间充当新收枪时长。
     * 这会导致拔枪过程中再次切枪时，服务端预测的新枪拔出时刻远早于客户端实际播放的收枪过渡。
     * SBM 每次打断拔枪都会播放一遍完整的收枪动画，因此这里的比较值置零，强制走完整的收枪时长分支。
     */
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

    /**
     * 原版把当前枪的原始收枪时长缓存在 currentPutAwayTimeS，并在下一次切枪时直接使用。
     * 这里不修改缓存值，而是在切枪时按玩家实体当时实际生效的工效（此时仍是旧枪的修饰符）缩放。
     */
    @ModifyExpressionValue(
            method = "draw",
            at = @At(
                    value = "FIELD",
                    target = "Lcom/tacz/guns/entity/shooter/ShooterDataHolder;currentPutAwayTimeS:F",
                    opcode = Opcodes.GETFIELD,
                    ordinal = 1))
    private float scalePutAwayTimeForDrawTimestamp(float original) {
        return gunsmithlib$scalePutAwayTime(original);
    }

    @Unique
    private float gunsmithlib$scalePutAwayTime(float rawPutAwayTime) {
        if (rawPutAwayTime <= 0) {
            // 空手/非枪械切到枪械时没有收枪过渡，SBM 会在下一个客户端 tick 才建立并驱动新枪的动画实例。
            // 给服务端起点补上这一段延迟；否则冷却会在动画真正开始前就结束。
            if (shooter instanceof net.minecraft.world.entity.player.Player
                    && ErgonomicsAdapter.getRawDrawTimeMillis(shooter.getMainHandItem()) > 0) {
                return 0.05F;
            }
            return rawPutAwayTime;
        }
        double ergonomics = ErgonomicsAdapter.getErgonomics(shooter);
        double scaledMillis = rawPutAwayTime / ergonomics * 1000.0;
        float result = (float) (rawPutAwayTime / ergonomics);
        if (shooter instanceof net.minecraft.world.entity.player.Player) {
            // SBM 在下一次客户端 tick（按 50ms 的常规 tick 计）才开始收枪，
            // 并且必须再经过一个完整 tick 检查才会结束过渡、开始拔新枪。
            // 将缩放后的收枪时长向上取整到整 tick，再加上这段启动延迟。
            long ticks = Math.max(1L, (long) Math.ceil(scaledMillis / 50.0 - 1e-6));
            result = (ticks * 50.0F + 50.0F) / 1000.0F;
        }
        return result;
    }

    /**
     * 原版冷却 = 新枪原始拔枪时长 - 已过去的时间。
     * 人机工效同时缩放拔枪动画与拔枪耗时：冷却结束时刻应为
     * drawTimestamp（新枪开始拔出的时刻）+ 新枪原始拔枪时长 / 新枪人机工效。
     */
    @ModifyReturnValue(method = "getDrawCoolDown", at = @At("RETURN"))
    private long scaleDrawCoolDown(long original) {
        // 原版在原始冷却归零后会直接返回 0，但低人机工效时动画仍在播放。
        // 因此不能根据原版返回值判断是否仍在拔枪，需要重新读取当前枪的原始拔枪时长。
        var totalRaw = gunsmithlib$getRawDrawTimeMillis();
        if (totalRaw < 0) {
            return original;
        }
        var ergonomics = ErgonomicsAdapter.getErgonomics(shooter);
        if (ergonomics <= 0) {
            return original;
        }
        var now = GunTime.nowMillis();
        var elapsed = now - data.drawTimestamp;
        var scaledRemaining = (long) (totalRaw / ergonomics) - elapsed - 5;
        return Math.max(0, scaledRemaining);
    }

    @Unique
    private long gunsmithlib$getRawDrawTimeMillis() {
        if (data.currentGunItem == null) {
            return -1;
        }
        return Gunsmith.getGunInfo(data.currentGunItem.get())
                .map(GunInfo::index)
                .map(index -> (long) (index.getGunData().getDrawTime() * 1000))
                .orElse(-1L);
    }

    @Shadow @Final private LivingEntity shooter;
    @Shadow @Final private ShooterDataHolder data;
}
