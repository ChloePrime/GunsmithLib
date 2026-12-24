package mod.chloeprime.gunsmithlib.client.animation;

import mod.chloeprime.gunsmithlib.common.internal.GlobalSpeedScaler;
import net.minecraft.client.Minecraft;

public class AnimationSpeedScaler {
    public static double getAnimationSpeedScale() {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return 1;
        }
        return GlobalSpeedScaler.getSpeedScale(player);
    }
}
