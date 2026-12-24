package mod.chloeprime.gunsmithlib.mixin.client.sbm;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.handler.FirstPersonRenderHandler;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import mod.chloeprime.gunsmithlib.common.internal.ErgonomicsAdapter;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = FirstPersonRenderHandler.class, remap = false)
public class MixinFirstPersonRenderHandler {
    private static @Unique @Nullable Object gunsmithlib$lastDrawingInstance;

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
        var record = ErgonomicsAdapter.getPutAwayRecordFor(player);
        var ergonomics = record.getPutAwaySpeedScale();
        var result = (long) (original / ergonomics);
        ErgonomicsAdapter.onFirstPersonSheatheStarted(player, result);
        return result;
    }

    /**
     * 新枪真正被 SBM 的动画 tick 驱动是从一个新的动画实例开始的。
     * 空手/非自定义物品直接切枪不会经过 finishTransition，因此不能用它作为唯一的拔枪起点。
     */
    @Inject(method = "tickHandAnimation", at = @At("HEAD"))
    private static void onTickHandAnimation(CallbackInfo ci, @Local(argsOnly = true) InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return;
        }
        var activeInstance = FirstPersonRenderHandler.getActiveAnimationInstance(hand);
        if (activeInstance == null) {
            gunsmithlib$lastDrawingInstance = null;
            return;
        }
        if (activeInstance == gunsmithlib$lastDrawingInstance) {
            return;
        }
        gunsmithlib$lastDrawingInstance = activeInstance;
        var player = Minecraft.getInstance().player;
        if (player != null) {
            ErgonomicsAdapter.onFirstPersonDrawStarted(player);
        }
    }
}
