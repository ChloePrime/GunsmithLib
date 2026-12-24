package mod.chloeprime.gunsmithlib.common.internal;

import com.google.common.collect.MapMaker;
import com.tacz.guns.api.event.common.GunDrawEvent;
import mod.chloeprime.gunsmithlib.api.common.GunAttributes;
import mod.chloeprime.gunsmithlib.proxies.ClientProxy;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

@Mod.EventBusSubscriber
public final class ErgonomicsAdapter {
    public static class PutAwaySpeedRecord {
        double currentSpeed = 1;
        double putAwaySpeed = 1;

        public double getPutAwaySpeedScale() {
            return putAwaySpeed;
        }

        public double getCurrentSpeedScale() {
            return currentSpeed;
        }
    }

    public static PutAwaySpeedRecord getPutAwayRecordFor(Entity shooter) {
        return PUT_AWAY_SPEED_RECORDS.computeIfAbsent(shooter, ignored -> new PutAwaySpeedRecord());
    }

    /**
     * 读取玩家实体当前实际生效的人机工效。
     * 这里包含实体自身的基础值与修饰符（如 /attribute 指令），以及当前手持枪械的物品修饰符。
     */
    public static double getErgonomics(LivingEntity shooter) {
        return shooter.getAttributeValue(GunAttributes.ERGONOMICS.get());
    }

    static final Map<Entity, PutAwaySpeedRecord> PUT_AWAY_SPEED_RECORDS = new MapMaker().weakKeys().makeMap();

    private ErgonomicsAdapter() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            return;
        }
        var shooter = event.player;
        var record = getPutAwayRecordFor(shooter);
        record.currentSpeed = getErgonomics(shooter);
    }

    @SubscribeEvent
    public static void onPutAway(GunDrawEvent event) {
        if (event.getEntity() == null) {
            return;
        }
        var entity = event.getEntity();
        var record = getPutAwayRecordFor(entity);
        // 本地玩家正在播放 SBM 收枪过渡时，后续切枪事件只是排队，不会重新开始收枪；
        // 此时必须保留最开始那把枪的速度，直到真正进入新枪的拔枪阶段。
        // 其他玩家没有本地第一人称过渡状态，仍按各自事件更新。
        var startsPutAway = event.getLogicalSide().isServer() || !ClientProxy.isFirstPersonPuttingAway(entity);
        if (startsPutAway) {
            record.putAwaySpeed = record.currentSpeed;
        }
    }
}
