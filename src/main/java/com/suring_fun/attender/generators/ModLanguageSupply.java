package com.suring_fun.attender.generators;

import java.util.function.Supplier;

public class ModLanguageSupply {
    public static Supplier<String> clientLangSupplier = () -> "en_us";

    public static String getLanguage() {
        return clientLangSupplier.get();
    }
}
