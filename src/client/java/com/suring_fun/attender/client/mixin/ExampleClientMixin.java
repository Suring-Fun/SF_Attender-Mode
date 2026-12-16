package com.suring_fun.attender.client.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A Mixin class designed to inject code into the Minecraft client's main class.
 * This is typically used for modifying or extending the behavior of Minecraft classes
 * in a modding environment.
 */
@Mixin(Minecraft.class)
public class ExampleClientMixin {
    /**
     * Injects a method into the 'run' method of the Minecraft class at the HEAD of execution.
     * This method is executed at the very beginning of the Minecraft.run() method.
     *
     * @param info The CallbackInfo object, providing context about the injection.
     */
    @Inject(at = @At("HEAD"), method = "run")
    private void init(CallbackInfo info) {
        // This code is injected into the start of Minecraft.run()V
    }
}
