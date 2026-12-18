package com.suring_fun.attender.generators;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.minecraft.util.RandomSource;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class MarkovNameGenerator {
    private final Map<String, Map<String, Integer>> transitions;

    public MarkovNameGenerator(String resourcePath) {
        Gson gson = new Gson();
        var stream = MarkovNameGenerator.class.getResourceAsStream(resourcePath);
        if (stream == null) {
            throw new IllegalArgumentException("File not found: " + resourcePath);
        }
        Type type = new TypeToken<Map<String, Map<String, Integer>>>(){}.getType();
        this.transitions = gson.fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), type);
    }

    public String generate(RandomSource random, int minLen, int maxLen) {
        for (int attempt = 0; attempt < 100; attempt++) {
            StringBuilder name = new StringBuilder();
            String context = "^^^";

            while (true) {
                Map<String, Integer> possibleNext = transitions.get(context);
                if (possibleNext == null || possibleNext.isEmpty() || name.length() > maxLen) {
                    break;
                }

                String nextChar = weightedRandom(possibleNext, random);
                if (nextChar.equals("$")) {
                    break;
                }

                name.append(nextChar);
                // Сдвигаем окно из 3 символов
                context = context.substring(1) + nextChar;
            }

            String result = name.toString();
            if (result.length() >= minLen && result.length() <= maxLen) {
                return result.substring(0, 1).toUpperCase() + result.substring(1);
            }
        }
        return "Steve"; // Запасное имя на случай сбоя
    }

    private String weightedRandom(Map<String, Integer> weights, RandomSource random) {
        int totalWeight = 0;
        for (int w : weights.values()) {
            totalWeight += w;
        }
        
        int r = random.nextInt(totalWeight);
        int cumulative = 0;

        for (Map.Entry<String, Integer> entry : weights.entrySet()) {
            cumulative += entry.getValue();
            if (r < cumulative) {
                return entry.getKey();
            }
        }
        return "$";
    }
}

