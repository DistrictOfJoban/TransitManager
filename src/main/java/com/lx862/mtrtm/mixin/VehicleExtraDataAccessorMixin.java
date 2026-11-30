package com.lx862.mtrtm.mixin;

import org.mtr.core.data.VehicleExtraData;
import org.mtr.core.data.VehicleRidingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.function.Predicate;

@Mixin(value = VehicleExtraData.class, remap = false)
public interface VehicleExtraDataAccessorMixin {
    @Invoker("removeRidingEntitiesIf")
    void mtrtm$removeRidingEntitiesIf(Predicate<VehicleRidingEntity> predicate);

    @Accessor("hasRidingEntityUpdate")
    void mtrtm$forceUpdate(boolean bl);

    @Invoker("setStoppingPoint")
    void mtrtm$setStoppingPoint(double distance);
}
