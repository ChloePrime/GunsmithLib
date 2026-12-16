package mod.chloeprime.gunsmithlib.mixin.client.minecraft;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import mod.chloeprime.gunsmithlib.client.GunsmithLibClient;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = GameRenderer.class, priority = Integer.MAX_VALUE)
public class MixinGameRendererHighPriority {
    @ModifyExpressionValue(
            method = "renderLevel",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;getFov(Lnet/minecraft/client/Camera;FZ)D"))
    private double captureFov(double fov) {
        GunsmithLibClient.capturedFov = fov;
        return fov;
    }
}
