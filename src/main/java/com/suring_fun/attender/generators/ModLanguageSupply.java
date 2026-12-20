package com.suring_fun.attender.generators;

import java.util.function.Supplier;

/**
 * Provides access to the active Minecraft language code without directly coupling
 * common or server-side logic to client-only classes.
 * <p>
 * On the client side, {@link #clientLangSupplier} should be overridden during mod
 * initialization to retrieve the actual selected language from the game options.
 */
public class ModLanguageSupply {

    /**
     * Supplier returning the current language code (e.g., {@code "en_us"}, {@code "ru_ru"}).
     * <p>
     * Defaults to {@code "en_us"} as a safe fallback for dedicated servers or uninitialized environments.
     */
    public static Supplier<String> clientLangSupplier = () -> "en_us";

    /**
     * Retrieves the currently active language code from {@link #clientLangSupplier}.
     *
     * @return the Minecraft language code string
     */
    public static String getLanguage() {
        return clientLangSupplier.get();
    }
}
