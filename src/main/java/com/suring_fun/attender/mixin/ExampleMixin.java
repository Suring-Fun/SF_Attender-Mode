package com.suring_fun.attender.mixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * This mixin targets the MinecraftServer class to inject code into the loadLevel method.
 */
@Mixin(MinecraftServer.class)
public class ExampleMixin {
    /**
     * Injects the 'init' method at the HEAD of the MinecraftServer.loadLevel() method.
     * This method is executed at the beginning of the loadLevel process.
     *
     * @param info The CallbackInfo object, providing context about the injection point.
     */
    @Inject(at = @At("HEAD"), method = "loadLevel")
    private void init(CallbackInfo info) {
        // This code is injected into the start of MinecraftServer.loadLevel()V
    }
}
