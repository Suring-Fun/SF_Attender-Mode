package com.suring_fun.attender.generators;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.minecraft.util.RandomSource;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Generates names based on a Markov chain model loaded from a JSON resource file.
 * The generator uses transition weights to determine the probability of the next character
 * in a sequence, mimicking linguistic patterns found in the provided data.
 */
public class MarkovNameGenerator {
    // Stores the transition map: Current Context (String) -> Map of Next Character (String) to its Weight (Integer).
    private final Map<String, Map<String, Integer>> transitions;

    /**
     * Constructs a MarkovNameGenerator by loading the transition map from a specified resource path.
     *
     * @param resourcePath The path to the JSON file containing the Markov chain transitions.
     * @throws IllegalArgumentException if the specified resource file cannot be found.
     */
    public MarkovNameGenerator(String resourcePath) {
        Gson gson = new Gson();
        var stream = MarkovNameGenerator.class.getResourceAsStream(resourcePath);
        if (stream == null) {
            throw new IllegalArgumentException("File not found: " + resourcePath);
        }
        Type type = new TypeToken<Map<String, Map<String, Integer>>>(){}.getType();
        this.transitions = gson.fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), type);
    }

    /**
     * Generates a name by traversing the Markov chain until a stopping condition is met or a maximum length is reached.
     *
     * @param random The RandomSource used for weighted selection of the next character.
     * @param minLen The minimum acceptable length for the generated name.
     * @param maxLen The maximum acceptable length for the generated name.
     * @return The generated name, capitalized, or "Steve" if generation fails after 100 attempts.
     */
    public String generate(RandomSource random, int minLen, int maxLen) {
        for (int attempt = 0; attempt < 100; attempt++) {
            StringBuilder name = new StringBuilder();
            // Start with a fixed context of "^^^" to initiate the name generation process.
            String context = "^^^";

            while (true) {
                Map<String, Integer> possibleNext = transitions.get(context);
                // Stop if no transitions exist for the current context, the context map is empty, or the name exceeds max length.
                if (possibleNext == null || possibleNext.isEmpty() || name.length() > maxLen) {
                    break;
                }

                String nextChar = weightedRandom(possibleNext, random);
                // Stop if the transition leads to the designated end-of-sequence marker ("$").
                if (nextChar.equals("$")) {
                    break;
                }

                name.append(nextChar);
                // Shift the context window by one character, appending the newly generated character.
                context = context.substring(1) + nextChar;
            }

            String result = name.toString();
            // Check if the generated name meets the required length constraints.
            if (result.length() >= minLen && result.length() <= maxLen) {
                // Capitalize the first letter of the resulting name.
                return result.substring(0, 1).toUpperCase() + result.substring(1);
            }
        }
        // Return a default name if the generation process fails to produce a valid name within 100 attempts.
        return "Steve";
    }

    /**
     * Select a character from the provided map based on its associated weight using a weighted random selection algorithm.
     *
     * @param weights A map where keys are characters and values are their selection weights.
     * @param random The RandomSource to use for selecting the character.
     * @return The selected character (String), or "$" if an error occurs during selection.
     */
    private String weightedRandom(Map<String, Integer> weights, RandomSource random) {
        int totalWeight = 0;
        // Calculate the sum of all weights in the map.
        for (int w : weights.values()) {
            totalWeight += w;
        }
        
        // Generate a random integer within the range of the total weight.
        int r = random.nextInt(totalWeight);
        int cumulative = 0;

        // Iterate through entries to find which character's cumulative weight range contains the random number.
        for (Map.Entry<String, Integer> entry : weights.entrySet()) {
            cumulative += entry.getValue();
            if (r < cumulative) {
                return entry.getKey();
            }
        }
        // Fallback return if the random number logic fails to select an entry.
        return "$";
    }
}
