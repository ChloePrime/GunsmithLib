package mod.chloeprime.gunsmithlib.common.internal;

import com.google.common.collect.MapMaker;
import com.tacz.guns.api.event.common.GunDrawEvent;
import com.tacz.guns.util.time.GunTime;
import mod.chloeprime.gunsmithlib.api.common.GunAttributes;
import mod.chloeprime.gunsmithlib.api.util.Gunsmith;
import mod.chloeprime.gunsmithlib.proxies.ClientProxy;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Mod.EventBusSubscriber
public final class ErgonomicsAdapter {
    public static class PutAwaySpeedRecord {
        double putAwaySpeed = 1;
        double drawSpeed = 1;
        boolean drawSpeedValid;
        double pendingDrawSpeed = 1;
        boolean pendingDrawSpeedValid;

        long sheatheEstimatedEnd = Long.MIN_VALUE;
        long drawStart = Long.MIN_VALUE;
        long drawEnd = Long.MIN_VALUE;
        boolean awaitingSheatheStart;

        public double getPutAwaySpeedScale() {
            return clamp(putAwaySpeed);
        }

        public double getDrawSpeedScale() {
            return clamp(drawSpeed);
        }

        public long getSheatheEstimatedEnd() {
            return sheatheEstimatedEnd;
        }

        public void setPutAwaySpeed(double speed) {
            putAwaySpeed = speed;
        }

        public void setSheatheEstimatedEnd(long end) {
            sheatheEstimatedEnd = end;
        }

        public boolean isAwaitingSheatheStart() {
            return awaitingSheatheStart;
        }

        public void setAwaitingSheatheStart(boolean awaiting) {
            awaitingSheatheStart = awaiting;
        }

        public boolean isDrawingAt(long now) {
            return drawStart != Long.MIN_VALUE && now >= drawStart && now < drawEnd;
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
        return clamp(shooter.getAttributeValue(GunAttributes.ERGONOMICS.get()));
    }

    /**
     * 在客户端物品切换的那一帧，实体身上的属性修饰符可能还没换成新枪的。
     * 因此从实体属性的基础值出发，保留非物品修饰符，再临时换上目标枪的物品修饰符，预测目标枪的工效。
     */
    public static double getErgonomicsForStack(LivingEntity shooter, ItemStack targetStack, @Nullable ItemStack replacedStack) {
        AttributeInstance instance = shooter.getAttribute(GunAttributes.ERGONOMICS.get());
        if (instance == null) {
            return 1;
        }
        Attribute attribute = GunAttributes.ERGONOMICS.get();
        var targetModifiers = targetStack.getAttributeModifiers(net.minecraft.world.entity.EquipmentSlot.MAINHAND).get(attribute);

        // 实时属性里可能还是旧枪（甚至更早一把枪）的物品修饰符，不能把它们当成本次目标枪的加成。
        Set<UUID> itemModifierIds = new HashSet<>();
        for (AttributeModifier modifier : targetModifiers) {
            itemModifierIds.add(modifier.getId());
        }
        if (replacedStack != null) {
            for (AttributeModifier modifier : replacedStack.getAttributeModifiers(net.minecraft.world.entity.EquipmentSlot.MAINHAND).get(attribute)) {
                itemModifierIds.add(modifier.getId());
            }
        }

        List<AttributeModifier> effectiveModifiers = new ArrayList<>();
        for (AttributeModifier modifier : instance.getModifiers()) {
            if (!itemModifierIds.contains(modifier.getId())) {
                effectiveModifiers.add(modifier);
            }
        }
        effectiveModifiers.addAll(targetModifiers);

        double addition = instance.getBaseValue();
        for (AttributeModifier modifier : effectiveModifiers) {
            if (modifier.getOperation() == AttributeModifier.Operation.ADDITION) {
                addition += modifier.getAmount();
            }
        }
        double value = addition;
        for (AttributeModifier modifier : effectiveModifiers) {
            if (modifier.getOperation() == AttributeModifier.Operation.MULTIPLY_BASE) {
                value += addition * modifier.getAmount();
            }
        }
        for (AttributeModifier modifier : effectiveModifiers) {
            if (modifier.getOperation() == AttributeModifier.Operation.MULTIPLY_TOTAL) {
                value *= 1.0 + modifier.getAmount();
            }
        }
        return clamp(value);
    }

    public static long getRawDrawTimeMillis(ItemStack stack) {
        return Gunsmith.getGunInfo(stack)
                .map(info -> info.index().getGunData())
                .map(data -> (long) (data.getDrawTime() * 1000))
                .orElse(0L);
    }

    static double clamp(double value) {
        return Math.max(0.001, value);
    }

    static final Map<Entity, PutAwaySpeedRecord> PUT_AWAY_SPEED_RECORDS = new MapMaker().weakKeys().makeMap();

    private ErgonomicsAdapter() {
    }

    @SubscribeEvent
    public static void onPutAway(GunDrawEvent event) {
        if (event.getEntity() == null) {
            return;
        }
        var entity = event.getEntity();
        var record = getPutAwayRecordFor(entity);
        var previous = event.getPreviousGunItem();
        var current = event.getCurrentGunItem();
        double oldErgonomics = getErgonomicsForStack(entity, previous, current);
        double newErgonomics = getErgonomicsForStack(entity, current, previous);

        // 只更新“下一把枪”的待用速度。若当前仍在新枪拔枪阶段，该阶段必须继续使用原来的速度。
        record.pendingDrawSpeed = newErgonomics;
        record.pendingDrawSpeedValid = true;

        // 本地玩家正在播放 SBM 收枪过渡时，后续切枪事件只是排队，不会重新开始收枪；
        // 此时必须保留最开始那把枪的速度，直到真正进入新枪的拔枪阶段。
        boolean puttingAway = event.getLogicalSide().isClient() && ClientProxy.isFirstPersonPuttingAway(entity);
        if (!puttingAway && !record.isAwaitingSheatheStart()) {
            record.putAwaySpeed = oldErgonomics;
            record.sheatheEstimatedEnd = Long.MIN_VALUE;
        }

    }

    /**
     * SBM 真正开始一轮新的收枪过渡时调用。记下预计结束时刻，供同一轮过渡中排队切枪时复用。
     */
    public static void onFirstPersonSheatheStarted(Player player, long durationMillis) {
        var record = getPutAwayRecordFor(player);
        long now = GunTime.nowMillis();
        record.setAwaitingSheatheStart(false);
        if (record.pendingDrawSpeedValid) {
            record.drawSpeed = record.pendingDrawSpeed;
            record.drawSpeedValid = true;
        }
        // SBM 的过渡在客户端 tick 中按整毫秒判定完成，实际结束还会再晚约一 tick。
        record.sheatheEstimatedEnd = now + Math.max(0, durationMillis) + 40L;
        record.drawStart = Long.MIN_VALUE;
        record.drawEnd = Long.MIN_VALUE;
    }

    /**
     * SBM 收枪过渡结束、新枪真正开始拔出时调用（主手）。从这里开始动画应使用新枪的工效。
     */
    public static void onFirstPersonDrawStarted(Player player) {
        var record = getPutAwayRecordFor(player);
        var now = GunTime.nowMillis();
        record.setAwaitingSheatheStart(false);
        ItemStack stack = player.getMainHandItem();
        if (record.pendingDrawSpeedValid) {
            record.drawSpeed = record.pendingDrawSpeed;
            record.drawSpeedValid = true;
        } else if (!record.drawSpeedValid) {
            record.drawSpeed = getErgonomicsForStack(player, stack, null);
            record.drawSpeedValid = true;
        }
        record.sheatheEstimatedEnd = Long.MIN_VALUE;
        record.drawStart = now;
        var rawDrawTime = getRawDrawTimeMillis(stack);
        record.drawEnd = now + (long) (rawDrawTime / record.getDrawSpeedScale());
    }
}
