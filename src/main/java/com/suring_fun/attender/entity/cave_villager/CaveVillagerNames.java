package com.suring_fun.attender.entity.cave_villager;

import java.io.IOException;
import java.io.InputStream;

import com.suring_fun.attender.generators.MarkovNameGenerator;
import com.suring_fun.attender.generators.NameTranslatorSeq;

/**
 * Registry and lifecycle holder for procedural name generation and neural transliteration
 * resources used by cave villagers.
 * <p>
 * Must be initialized during mod setup via {@link #register()} before any cave villager
 * entities attempt to resolve their display names.
 */
public class CaveVillagerNames {

    /**
     * Markov chain generator used to produce base English-style procedural names.
     */
    public static MarkovNameGenerator NAMES;

    /**
     * Sequence-to-sequence neural model used to transliterate generated names into
     * localized variants (such as modern Russian and pre-reform Russian).
     */
    public static NameTranslatorSeq LLM_TRANSLATOR;

    /**
     * Loads and initializes the Markov name dataset and the quantized neural
     * transliteration model from the mod's classpath resources.
     *
     * @throws IOException if either resource file is missing, unreadable, or has an invalid format
     */
    public static void register() throws IOException {
        NAMES = new MarkovNameGenerator(
                "/data/sf_attender_mode/names/euro_names.json");

        try (InputStream modelStream = CaveVillagerNames.class
                .getResourceAsStream("/data/sf_attender_mode/names/translator_seq_32d_beam_to_greedy_dpo_final.bin")) {
            if (modelStream == null) {
                throw new IOException("Missing resource: /data/sf_attender_mode/names/translator_seq_32d_beam_to_greedy_dpo_final.bin");
            }
            LLM_TRANSLATOR = new NameTranslatorSeq(modelStream);
        }
    }
}
