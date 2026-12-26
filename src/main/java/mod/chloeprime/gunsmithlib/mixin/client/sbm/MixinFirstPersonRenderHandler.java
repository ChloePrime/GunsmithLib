package mod.chloeprime.gunsmithlib.mixin.client.sbm;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.animation.IFPAnimationInstance;
import com.github.mcmodderanchor.simplebedrockmodel.v1.client.handler.FirstPersonRenderHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import mod.chloeprime.gunsmithlib.common.internal.ErgonomicsAdapter;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = FirstPersonRenderHandler.class, remap = false)
public class MixinFirstPersonRenderHandler {
    private static @Unique IFPAnimationInstance gunsmith$lastDrawingInstance;

    // 只有真正开始收枪时才会走到这里。过渡中滚轮改选只更新目标，不会覆盖这次收枪的倍率。
    @WrapOperation(
            method = "beginSwitch",
            at = @At(value = "INVOKE", target = "Lcom/github/mcmodderanchor/simplebedrockmodel/v1/client/handler/FirstPersonRenderHandler;calculateSheatheDuration(Lnet/minecraft/world/item/ItemStack;)J"))
    private static long scaleSheatheDuration(ItemStack previous, Operation<Long> original, @Local(name = "hand") InteractionHand hand) {
        long rawMillis = original.call(previous);
        var player = Minecraft.getInstance().player;
        if (hand != InteractionHand.MAIN_HAND || player == null) {
            return rawMillis;
        }
        gunsmith$lastDrawingInstance = null;
        var duration = ErgonomicsAdapter.beginPutAway(player, previous, rawMillis);
        var cdh = IClientPlayerGunOperator.fromLocalPlayer(player).getDataHolder();
        cdh.clientDrawTimestamp = ErgonomicsAdapter.getPutAwayEnd(player);
        return duration;
    }

    // 空手切枪不经过 finishTransition。以可渲染实例第一次实际触发 draw 为准，跳过仍在收枪的旧实例。
    @Inject(
            method = "tickHandAnimation",
            at = @At(value = "INVOKE", target = "Lcom/github/mcmodderanchor/simplebedrockmodel/v1/client/animation/IFPAnimationInstance;triggerDraw()V"))
    private static void onDraw(CallbackInfo ci, @Local(argsOnly = true) InteractionHand hand, @Local(name = "ani") IFPAnimationInstance instance) {
        if (hand != InteractionHand.MAIN_HAND || FirstPersonRenderHandler.shouldLockVanilla(hand) || instance == gunsmith$lastDrawingInstance) {
            return;
        }
        var player = Minecraft.getInstance().player;
        if (player != null) {
            gunsmith$lastDrawingInstance = instance;
            ErgonomicsAdapter.beginDraw(player, instance.currentItem());
        }
    }

    @Inject(method = "reset", at = @At("HEAD"))
    private static void onReset(CallbackInfo ci) {
        gunsmith$lastDrawingInstance = null;
    }
}
