package com.lx862.mtrtm.mixin;

import com.lx862.mtrtm.servlet.DepotServlet;
import org.mtr.core.Main;
import org.mtr.core.servlet.Webserver;
import org.mtr.core.simulation.Simulator;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;
import org.mtr.libraries.org.eclipse.jetty.servlet.ServletHolder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;
import java.util.function.Consumer;

@Mixin(value = Main.class, remap = false)
public class MainMixin {
    @Shadow
    @Final
    private Webserver webserver;

    @Shadow
    @Final
    private ObjectImmutableList<Simulator> simulators;

    @Inject(method = "<init>", at = @At(value = "INVOKE", target = "Lorg/mtr/core/servlet/Webserver;start()V"))
    private void mtrtm$addExtraServlet(Path rootPath, int webserverPort, boolean threadedSimulation, boolean threadedFileLoading, Consumer additionalWebserverSetup, String[] dimensions, CallbackInfo ci) {
        webserver.addServlet(new ServletHolder(new DepotServlet(this.simulators)), "/mtrtm/api/depot/*");
    }
}
