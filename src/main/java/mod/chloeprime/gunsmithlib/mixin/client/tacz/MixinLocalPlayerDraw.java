package mod.chloeprime.gunsmithlib.mixin.client.tacz;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.tacz.guns.client.gameplay.LocalPlayerDraw;
import com.tacz.guns.util.time.GunTime;
import mod.chloeprime.gunsmithlib.common.internal.ErgonomicsAdapter;
import net.minecraft.client.player.LocalPlayer;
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
    private long scalePutAwayTime(long original) {
        long now = GunTime.nowMillis();
        // 此时 GunDrawEvent 还没触发，取当前 tick 之前仍生效的旧枪工效。
        var scale = ErgonomicsAdapter.getPutAwayRecordFor(player).getCurrentSpeedScale();
        return now + (long) ((original - now) / scale);
    }

    @Shadow @Final private LocalPlayer player;
}
