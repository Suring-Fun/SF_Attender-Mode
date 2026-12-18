package com.suring_fun.attender.mixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Provides a mixin for the MinecraftServer class to hook into the level loading process.
 * This allows custom logic to execute at the beginning of level loading.
 */
@Mixin(MinecraftServer.class)
public class ExampleMixin {
    // ==================== FIELDS ====================

    // ==================== METHODS ====================

    /**
     * Injects a method named 'init' at the HEAD of the MinecraftServer.loadLevel() method.
     * This ensures that the injected code runs immediately when the server begins loading a new level.
     *
     * @param info The CallbackInfo object, providing context about the injection point.
     */
    @Inject(at = @At("HEAD"), method = "loadLevel")
    private void init(CallbackInfo info) {
        // This code is injected into the start of MinecraftServer.loadLevel()V
    }
}
