package mod.chloeprime.gunsmithlib.common.internal;

import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.entity.ReloadState;
import com.tacz.guns.util.time.GunTime;
import mod.chloeprime.gunsmithlib.api.common.GunAttributes;
import mod.chloeprime.gunsmithlib.proxies.ClientProxy;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import java.util.Objects;

public class GlobalSpeedScaler {
    public static double getSpeedScale(@Nonnull LivingEntity shooter) {
        Objects.requireNonNull(shooter);

        var operator = IGunOperator.fromLivingEntity(shooter);
        var isReloading = operator.getSynReloadState().getStateType() != ReloadState.StateType.NOT_RELOADING;
        if (isReloading) {
            return shooter.getAttributeValue(GunAttributes.RELOAD_SPEED.get());
        }
        var record = ErgonomicsAdapter.getPutAwayRecordFor(shooter);
        if (ClientProxy.isFirstPersonPuttingAway(shooter)) {
            return record.getPutAwaySpeedScale();
        }
        var now = GunTime.nowMillis();
        if (record.isDrawingAt(now)) {
            return record.getDrawSpeedScale();
        }
        return 1;
    }

    public static abstract sealed class TimeTracker {
        public static TimeTracker createMillisTracker() {
            return new SBMMillis();
        }

        @SuppressWarnings("unused")
        public static TimeTracker createNanosTracker() {
            return new SBMNanos();
        }

        private long lastUnscaled;
        private long lastScaled;

        public TimeTracker() {
            lastUnscaled = lastScaled = getUnscaledCurrentTime();
        }

        public long updateAndGet(long original, double scale) {
            var deltaUnscaled = original - lastUnscaled;
            lastUnscaled += deltaUnscaled;
            lastScaled += (long) (deltaUnscaled * scale);
            return lastScaled;
        }

        protected abstract long getUnscaledCurrentTime();

        public static final class SBMMillis extends TimeTracker {
            @Override
            protected long getUnscaledCurrentTime() {
                return GunTime.nowMillis();
            }
        }

        public static final class SBMNanos extends TimeTracker {
            @Override
            protected long getUnscaledCurrentTime() {
                return GunTime.nowNanos();
            }
        }
    }
}
