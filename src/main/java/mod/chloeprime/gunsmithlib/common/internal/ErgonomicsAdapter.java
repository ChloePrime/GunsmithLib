package mod.chloeprime.gunsmithlib.common.internal;

import cn.chloeprime.commons.lang4.VisibleForPatching;
import cn.chloeprime.commons.rpc.RPC;
import cn.chloeprime.commons.rpc.RPCContext;
import cn.chloeprime.commons.rpc.RPCFlow;
import cn.chloeprime.commons.rpc.RPCTarget;
import cn.chloeprime.commons.rpc.RemoteCallable;
import com.google.common.collect.MapMaker;
import com.tacz.guns.util.time.GunTime;
import mod.chloeprime.gunsmithlib.api.common.GunAttributes;
import mod.chloeprime.gunsmithlib.api.util.Gunsmith;
import mod.chloeprime.gunsmithlib.proxies.ClientProxy;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * @since 7.4.0
 */
@ApiStatus.Internal
@Mod.EventBusSubscriber
public final class ErgonomicsAdapter {
    /**
     * @since 7.5.0
     */
    @VisibleForPatching
    public static final class AnimationState {
        private double putAwaySpeed = 1;
        private long putAwayEnd;
        private double drawSpeed = 1;
        private long drawEnd;
        private boolean requested;
        private @Nullable AttributeInstance withoutMainHand;
    }

    /**
     * @since 7.5.0
     */
    @VisibleForPatching
    public static final class ServerState {
        private final Set<AttributeModifier> equipped = Collections.newSetFromMap(new IdentityHashMap<>());
        private boolean clientReady;
        private @Nullable AttributeInstance lastSent;
        private int sentCount;
    }

    private static final Map<LivingEntity, AnimationState> ANIMATIONS = new MapMaker().weakKeys().makeMap();
    private static final Map<LivingEntity, ServerState> SERVER_STATES = new MapMaker().weakKeys().makeMap();

    private ErgonomicsAdapter() {
    }

    private static AnimationState stateFor(LivingEntity shooter) {
        return ANIMATIONS.computeIfAbsent(shooter, ignored -> new AnimationState());
    }

    /** @since 7.5.0 */
    public static long beginPutAway(LivingEntity shooter, ItemStack stack, long rawMillis) {
        var state = stateFor(shooter);
        state.drawEnd = 0;
        state.putAwaySpeed = Gunsmith.getGunInfo(stack).isPresent() ? speedFor(state.withoutMainHand, stack) : 1;
        var duration = (long) (rawMillis / state.putAwaySpeed);
        state.putAwayEnd = GunTime.nowMillis() + duration;
        return duration;
    }

    /** @since 7.5.0 */
    public static void beginDraw(LivingEntity shooter, ItemStack stack) {
        var state = stateFor(shooter);
        var rawMillis = getRawDrawTimeMillis(stack);
        state.drawSpeed = rawMillis > 0 ? speedFor(state.withoutMainHand, stack) : 1;
        state.drawEnd = GunTime.nowMillis() + (long) (rawMillis / state.drawSpeed);
    }

    /** @since 7.5.0 */
    public static long getPutAwayEnd(LivingEntity shooter) {
        return stateFor(shooter).putAwayEnd;
    }

    static double getPutAwaySpeed(LivingEntity shooter) {
        return stateFor(shooter).putAwaySpeed;
    }

    static boolean isDrawing(LivingEntity shooter) {
        return GunTime.nowMillis() < stateFor(shooter).drawEnd;
    }

    static double getDrawSpeed(LivingEntity shooter) {
        return stateFor(shooter).drawSpeed;
    }

    /** @since 7.4.0 */
    public static long getRawDrawTimeMillis(ItemStack stack) {
        return Gunsmith.getGunInfo(stack)
                .map(info -> (long) (info.index().getGunData().getDrawTime() * 1000))
                .orElse(0L);
    }

    /**
     * 只保留本次原版实际装入主手的修饰符对象。重新查询物品会得到新实例，无法判断来源。
     * @since 7.5.0
     */
    public static void onEquip(LivingEntity shooter, Collection<AttributeModifier> modifiers) {
        if (modifiers.isEmpty()) {
            var state = SERVER_STATES.get(shooter);
            if (state != null) {
                state.equipped.clear();
            }
            return;
        }
        // AttributeModifier.equals 只比较 ID，必须按对象身份区分后来覆盖它的其他来源。
        var equipped = SERVER_STATES.computeIfAbsent(shooter, ignored -> new ServerState()).equipped;
        equipped.clear();
        equipped.addAll(modifiers);
    }

    /** @since 7.5.0 */
    @SubscribeEvent
    public static void onUnequip(LivingEquipmentChangeEvent event) {
        // 空手时原版会跳过 addTransientAttributeModifiers。
        if (event.getSlot() == EquipmentSlot.MAINHAND && event.getTo().isEmpty()) {
            onEquip(event.getEntity(), Set.of());
        }
    }

    private static AttributeInstance withoutMainHand(AttributeInstance live, Set<AttributeModifier> equipped) {
        var result = new AttributeInstance(live.getAttribute(), ignored -> {});
        result.setBaseValue(live.getBaseValue());
        for (var modifier : live.getModifiers()) {
            if (!equipped.contains(modifier)) {
                // 仅在副本上标为永久，让原版 save() 同时序列化药水等临时加成。
                result.addPermanentModifier(modifier);
            }
        }
        return result;
    }

    /** @since 7.5.0 */
    public static double serverSpeedFor(LivingEntity shooter, ItemStack stack) {
        var live = shooter.getAttribute(GunAttributes.ERGONOMICS.get());
        if (live == null) {
            return 1;
        }
        var state = SERVER_STATES.get(shooter);
        return speedFor(withoutMainHand(live, state == null ? Set.of() : state.equipped), stack);
    }

    /**
     * 原版属性包包含服务器主手，快切时可能落后多个槽位。只在非主手部分发生变化时另行同步给本人。
     * @since 7.5.0
     */
    @SubscribeEvent
    public static void syncErgonomics(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        // 等本地玩家就绪后再请求首次同步，避免登录时 RPC 方法表和玩家实体尚未初始化。
        if (event.player.isLocalPlayer()) {
            var animation = stateFor(event.player);
            if (!animation.requested) {
                animation.requested = true;
                RPC.call(RPCTarget.toServer(), ErgonomicsAdapter::requestErgonomics);
            }
            return;
        }
        if (!(event.player instanceof ServerPlayer player)) {
            return;
        }
        var state = SERVER_STATES.get(player);
        if (state == null || !state.clientReady) {
            return;
        }
        var live = player.getAttribute(GunAttributes.ERGONOMICS.get());
        if (live == null) {
            return;
        }
        if (hasChanged(live, state)) {
            var snapshot = withoutMainHand(live, state.equipped);
            RPC.call(RPCTarget.to(player), ErgonomicsAdapter::receiveErgonomics, player.getId(), snapshot.save());
            state.lastSent = snapshot;
            state.sentCount = snapshot.getModifiers().size();
        }
    }

    // 修饰符不可变，未变化时跳过属性复制和 NBT 编码。
    private static boolean hasChanged(AttributeInstance live, ServerState state) {
        var sent = state.lastSent;
        if (sent == null || live.getBaseValue() != sent.getBaseValue()) {
            return true;
        }
        int count = 0;
        for (var modifier : live.getModifiers()) {
            if (!state.equipped.contains(modifier)) {
                if (sent.getModifier(modifier.getId()) != modifier) {
                    return true;
                }
                ++count;
            }
        }
        return count != state.sentCount;
    }

    @RemoteCallable(flow = RPCFlow.CLIENT_TO_SERVER)
    private static void requestErgonomics() {
        var player = RPCContext.getSenderPlayer();
        if (player != null) {
            var state = SERVER_STATES.computeIfAbsent(player, ignored -> new ServerState());
            state.clientReady = true;
            state.lastSent = null;
        }
    }

    @RemoteCallable(flow = RPCFlow.SERVER_TO_CLIENT)
    private static void receiveErgonomics(int playerId, CompoundTag snapshot) {
        if (!(ClientProxy.clientLevel().map(level -> level.getEntity(playerId)).orElse(null) instanceof Player player)) {
            return;
        }
        var attribute = new AttributeInstance(GunAttributes.ERGONOMICS.get(), ignored -> {});
        attribute.load(snapshot);
        stateFor(player).withoutMainHand = attribute;
    }

    private static double speedFor(@Nullable AttributeInstance base, ItemStack stack) {
        var attribute = GunAttributes.ERGONOMICS.get();
        var result = new AttributeInstance(attribute, ignored -> {});
        if (base != null) {
            result.replaceFrom(base);
        }
        for (var modifier : stack.getAttributeModifiers(EquipmentSlot.MAINHAND).get(attribute)) {
            // 仅在应用目标物品时遵循原版同 ID 替换规则，不修改快照。
            result.removeModifier(modifier.getId());
            result.addTransientModifier(modifier);
        }
        return result.getValue();
    }
}
