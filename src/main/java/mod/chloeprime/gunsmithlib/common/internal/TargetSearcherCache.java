package mod.chloeprime.gunsmithlib.common.internal;

import mod.chloeprime.gunsmithlib.api.util.TargetSearcher;
import mod.chloeprime.gunsmithlib.proxies.ClientProxy;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Mod.EventBusSubscriber
public final class TargetSearcherCache {
    public record CacheKey(LivingEntity shooter, double range, double maxAngle, float partialTicks) {
    }

    public static final ThreadLocal<Map<CacheKey, TargetSearcher.SearchResult>> CACHE_MAP = ThreadLocal.withInitial(HashMap::new);

    /**
     * 如果线程不支持那么使用这个缓存会导致 Entity 内存泄漏。
     * @param thread 待检测的线程
     * @return 该线程是否支持火控缓存
     */
    public static boolean isThreadSupported(@Nullable Thread thread) {
        if (thread != null) {
            // Client Thread
            if (ClientProxy.clientThread().orElse(null) == thread) {
                return true;
            }
            // Server Thread
            if (Optional.ofNullable(ServerLifecycleHooks.getCurrentServer())
                    .map(MinecraftServer::getRunningThread)
                    .orElse(null) == thread
            ) {
                return true;
            }
        }
        // Unsupported Threads
        if (FMLLoader.isProduction()) {
            return false;
        }
        throw new IllegalStateException("This thread does not support target searcher cache");
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onClientTickEnds(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            return;
        }
        onTickEnds();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onServerTickEnds(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            return;
        }
        onTickEnds();
    }

    private static void onTickEnds() {
        CACHE_MAP.get().clear();
    }

    private TargetSearcherCache() {
    }
}
