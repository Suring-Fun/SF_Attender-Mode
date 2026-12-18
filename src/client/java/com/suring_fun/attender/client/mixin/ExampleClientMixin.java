package com.suring_fun.attender.client.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixin class targeting the Minecraft client's main class to inject custom logic.
 * This allows for modification or extension of Minecraft's behavior during its main execution loop.
 */
@Mixin(Minecraft.class)
public class ExampleClientMixin {
    /**
     * Injects a method into the 'run' method of the Minecraft class at the HEAD of execution.
     * This ensures the injected code runs at the very beginning of every call to Minecraft.run().
     *
     * @param info The CallbackInfo object, providing context about the injection.
     */
    @Inject(at = @At("HEAD"), method = "run")
    private void init(CallbackInfo info) {
        // Placeholder for initialization logic to be executed at the start of the game loop.
    }
}
