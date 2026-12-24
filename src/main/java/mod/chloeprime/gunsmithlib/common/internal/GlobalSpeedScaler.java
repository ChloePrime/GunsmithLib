package mod.chloeprime.gunsmithlib.common.internal;

import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.entity.ReloadState;
import com.tacz.guns.entity.shooter.ShooterDataHolder;
import com.tacz.guns.util.time.GunTime;
import mod.chloeprime.gunsmithlib.api.common.GunAttributes;
import mod.chloeprime.gunsmithlib.proxies.ClientProxy;
import net.minecraft.world.entity.LivingEntity;

import java.util.Objects;

public class GlobalSpeedScaler {
    public static double getSpeedScale(LivingEntity shooter) {
        Objects.requireNonNull(shooter);

        var operator = IGunOperator.fromLivingEntity(shooter);
        var isReloading = operator.getSynReloadState().getStateType() != ReloadState.StateType.NOT_RELOADING;
        if (isReloading) {
            return shooter.getAttributeValue(GunAttributes.RELOAD_SPEED.get());
        }
        ShooterDataHolder sdh = operator.getDataHolder();
        var drawTime = GunTime.nowMillis() - ClientProxy.getDrawTimestamp(shooter, sdh.drawTimestamp);
        // clientDrawTimestamp 是旧枪收枪结束/新枪开始拔出的时刻，只有未到该时刻才播放收枪动画。
        var isPutAway = drawTime < 0;
        if (isPutAway) {
            return ErgonomicsAdapter.getPutAwayRecordFor(shooter).getPutAwaySpeedScale();
        }
        var isDrawing = operator.getSynDrawCoolDown() > 0;
        if (isDrawing) {
            return shooter.getAttributeValue(GunAttributes.ERGONOMICS.get());
        }
        return 1;
    }

    public static abstract sealed class TimeTracker {
        public static TimeTracker createMillisTracker() {
            return new SBMMillis();
        }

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
