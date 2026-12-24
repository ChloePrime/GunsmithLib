package mod.chloeprime.gunsmithlib.mixin.client.tacz;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.tacz.guns.client.gameplay.LocalPlayerDraw;
import com.tacz.guns.util.time.GunTime;
import mod.chloeprime.gunsmithlib.api.util.Gunsmith;
import mod.chloeprime.gunsmithlib.common.internal.ErgonomicsAdapter;
import mod.chloeprime.gunsmithlib.proxies.ClientProxy;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LocalPlayerDraw.class, remap = false)
public class MixinLocalPlayerDraw {
    @Definition(id = "nowMillis", method = "Lcom/tacz/guns/util/time/GunTime;nowMillis()J")
    @Definition(id = "drawTime", local = @Local(type = long.class, index = 3))
    @Expression("nowMillis() + drawTime")
    @ModifyExpressionValue(method = "getDrawTime", at = @At("MIXINEXTRAS:EXPRESSION"))
    private long scalePutAwayTime(long original, @Local(argsOnly = true) ItemStack lastItem) {
        var now = GunTime.nowMillis();
        var record = ErgonomicsAdapter.getPutAwayRecordFor(player);

        // SBM 已经开始收枪（或本轮收枪已安排、等待下一渲染 tick 开始）时，
        // 后续切枪只会排队，不会重播收枪动画，沿用这一轮过渡的结束时刻与旧枪速度。
        if (ClientProxy.isFirstPersonPuttingAway(player) || record.isAwaitingSheatheStart()) {
            long estimatedEnd = record.getSheatheEstimatedEnd();
            return estimatedEnd == Long.MIN_VALUE ? original : estimatedEnd;
        }

        // 原版这里可能传入上一把枪已经过去的时间；SBM 打断拔枪时会完整重播旧枪的收枪动画，
        // 因此必须按旧枪完整的原始收枪时长和旧枪当时的人机工效重新计算。
        var info = Gunsmith.getGunInfo(lastItem);
        if (info.isEmpty()) {
            return original;
        }
        var rawPutAway = (long) (info.get().index().getGunData().getPutAwayTime() * 1000);
        if (rawPutAway <= 0) {
            return original;
        }
        var ergonomics = ErgonomicsAdapter.getErgonomicsForStack(player, lastItem, player.getMainHandItem());
        var result = now + (long) (rawPutAway / ergonomics);
        record.setPutAwaySpeed(ergonomics);
        record.setSheatheEstimatedEnd(result);
        record.setAwaitingSheatheStart(true);
        return result;
    }

    @Shadow @Final private LocalPlayer player;
}
