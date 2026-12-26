package mod.chloeprime.gunsmithlib.mixin.client.tacz;

import com.tacz.guns.client.gameplay.LocalPlayerDataHolder;
import com.tacz.guns.client.gameplay.LocalPlayerDraw;
import com.tacz.guns.util.time.GunTime;
import mod.chloeprime.gunsmithlib.common.internal.ErgonomicsAdapter;
import mod.chloeprime.gunsmithlib.proxies.ClientProxy;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LocalPlayerDraw.class, remap = false)
public class MixinLocalPlayerDraw {
    @Shadow @Final private LocalPlayer player;
    @Shadow @Final private LocalPlayerDataHolder data;

    @Inject(method = "draw", at = @At("TAIL"))
    private void onSelectionChanged(CallbackInfo ci) {
        // TaCZ 在 tick 首尾都检测换槽，SBM 只在 tick 开头切换实例。
        // 排队时保留实际收枪的结束时间，不能把途经槽位的收枪时长写入瞄准判定。
        data.clientDrawTimestamp = ClientProxy.isFirstPersonPuttingAway(player)
                ? ErgonomicsAdapter.getPutAwayEnd(player)
                : GunTime.nowMillis();
    }
}
