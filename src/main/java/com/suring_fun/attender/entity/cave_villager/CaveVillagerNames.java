package com.suring_fun.attender.entity.cave_villager;

import java.io.IOException;

import com.suring_fun.attender.generators.MarkovNameGenerator;
import com.suring_fun.attender.generators.NameTranslatorSeq;

public class CaveVillagerNames {
    public static MarkovNameGenerator NAMES;
    public static NameTranslatorSeq LLM_TRANSLATOR;

    public static void register() throws IOException {
        NAMES = new MarkovNameGenerator(
                "/data/sf_attender_mode/names/euro_names.json");
        LLM_TRANSLATOR = new NameTranslatorSeq(
                CaveVillagerNames.class.getResourceAsStream("/data/sf_attender_mode/names/translator_seq_32d.bin"));

    }
}
