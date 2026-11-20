package com.lx862.mtrtm.mixin;

import org.mtr.core.data.PathData;
import org.mtr.core.data.Vehicle;
import org.mtr.core.data.VehicleExtraData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Vehicle.class, remap = false)
public abstract class VehicleMixin {
    @Shadow
    @Final
    public VehicleExtraData vehicleExtraData;

    @Inject(method = "simulateInDepot", at = @At("HEAD"))
    private void mtrtm$resetStopPoint(CallbackInfo ci) {
        double firstStoppingPoint = 0;
        for(PathData pathData : vehicleExtraData.immutablePath) {
            if(pathData.getDwellTime() > 0) {
                firstStoppingPoint = pathData.getEndDistance();
            }
        }

        if(vehicleExtraData.getStoppingPoint() > firstStoppingPoint) {
            ((VehicleExtraDataAccessorMixin)vehicleExtraData).mtrtm$setStoppingPoint(firstStoppingPoint);
        }
    }
}