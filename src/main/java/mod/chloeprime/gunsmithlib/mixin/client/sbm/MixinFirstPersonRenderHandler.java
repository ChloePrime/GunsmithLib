package mod.chloeprime.gunsmithlib.mixin.client.sbm;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.handler.FirstPersonRenderHandler;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import mod.chloeprime.gunsmithlib.common.internal.ErgonomicsAdapter;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FirstPersonRenderHandler.class, remap = false)
public class MixinFirstPersonRenderHandler {
    /**
     * SBM 的第一人称过渡时长原本直接使用旧枪的原始收枪时长。
     * 收枪动画已按人机工效变速，因此过渡时长也必须按旧枪的人机工效同比缩放，
     * 否则旧枪动画播完后还要空等差额时间，才会初始化新枪的拔枪动画。
     */
    @ModifyReturnValue(method = "calculateSheatheDuration", at = @At("RETURN"))
    private static long scaleSheatheDuration(long original) {
        if (original <= 0) {
            return original;
        }
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return original;
        }
        // GunDrawEvent 已记录旧枪在切枪前实际生效的人机工效，包含玩家实体自身的属性修饰符。
        double ergonomics = ErgonomicsAdapter.getPutAwayRecordFor(player).getPutAwaySpeedScale();
        if (ergonomics <= 0) {
            return original;
        }
        return (long) (original / ergonomics);
    }
}
