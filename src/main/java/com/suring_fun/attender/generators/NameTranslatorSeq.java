package com.suring_fun.attender.generators;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class NameTranslatorSeq {
    public enum Lang {
        EN_US(-1),
        RU_RU(0),
        RPR(1);

        public final int id;

        Lang(int id) {
            this.id = id;
        }
    }

    private final int vocabSize;
    private final int dim;
    private final int heads;
    private final int headDim;
    private final int context;
    private final int layers;
    private final float invScale;

    private final String[] vocab;
    private final Map<String, Integer> charToIdx = new HashMap<>();
    private final int padIdx;
    private final int bosIdx;
    private final int eosIdx;

    // Параметры модели (деквантованные во float для быстрого инференса)
    private final float[][][][] inputKeys; // [numLangs][vocab][layers][dim]
    private final float[][][][] inputValues; // [numLangs][vocab][layers][dim]
    private final float[][][] inputPos; // [context][layers][dim]

    private final float[][][] tgtEmb; // [numLangs][vocab][dim]
    private final float[][] tgtPos; // [context][dim]

    private final float[][][] qSelf; // [layers][dim][dim]
    private final float[][][] kSelf; // [layers][dim][dim]
    private final float[][][] vSelf; // [layers][dim][dim]
    private final float[][][] qCross; // [layers][dim][dim]

    private final float[][][] ffnW1; // [layers][dim][dim*2]
    private final float[][] ffnB1; // [layers][dim*2]
    private final float[][][] ffnW2; // [layers][dim*2][dim]
    private final float[][] ffnB2; // [layers][dim]

    private final float[][] classifier; // [dim][vocab]
    private final float[] classifierB; // [vocab]

    public NameTranslatorSeq(InputStream stream) throws IOException {
        try (DataInputStream in = new DataInputStream(stream)) {
            byte[] magic = new byte[4];
            in.readFully(magic);
            if (!new String(magic, StandardCharsets.US_ASCII).equals("TRS2")) {
                throw new IOException("Invalid translator_seq.bin header (expected TRS2)");
            }

            this.vocabSize = in.readInt();
            this.dim = in.readInt();
            this.heads = in.readInt();
            this.headDim = this.dim / this.heads;
            this.context = in.readInt();
            this.layers = in.readInt();
            int numLangs = in.readInt();
            float quantScale = in.readFloat();
            this.invScale = 1.0f / quantScale;

            this.vocab = new String[vocabSize];
            for (int i = 0; i < vocabSize; i++) {
                int len = in.readUnsignedShort();
                byte[] bytes = new byte[len];
                in.readFully(bytes);
                String tok = new String(bytes, StandardCharsets.UTF_8);
                this.vocab[i] = tok;
                this.charToIdx.put(tok, i);
            }

            this.padIdx = charToIdx.getOrDefault("<PAD>", 0);
            this.bosIdx = charToIdx.getOrDefault("<BOS>", 1);
            this.eosIdx = charToIdx.getOrDefault("<EOS>", 2);

            // Порядок чтения строго совпадает с _ordered_tensors() в translator_seq.py
            this.inputKeys = read4D(in, numLangs, vocabSize, layers, dim);
            this.inputValues = read4D(in, numLangs, vocabSize, layers, dim);
            this.inputPos = read3D(in, context, layers, dim);

            this.tgtEmb = read3D(in, numLangs, vocabSize, dim);
            this.tgtPos = read2D(in, context, dim);

            this.qSelf = read3D(in, layers, dim, dim);
            this.kSelf = read3D(in, layers, dim, dim);
            this.vSelf = read3D(in, layers, dim, dim);
            this.qCross = read3D(in, layers, dim, dim);

            this.ffnW1 = read3D(in, layers, dim, dim * 2);
            this.ffnB1 = read2D(in, layers, dim * 2);
            this.ffnW2 = read3D(in, layers, dim * 2, dim);
            this.ffnB2 = read2D(in, layers, dim);

            this.classifier = read2D(in, dim, vocabSize);
            this.classifierB = read1D(in, vocabSize);
        }
    }

    public String translate(String englishName, Lang targetLang) {
        if (englishName == null || englishName.isEmpty()) {
            return "";
        }
        if (targetLang == Lang.EN_US || targetLang.id < 0) {
            return capitalizeWords(englishName);
        }

        String lower = englishName.toLowerCase(Locale.ROOT);
        int maxChars = context - 2;
        int len = Math.min(lower.length(), maxChars);
        int srcLen = len + 2;

        int[] srcIds = new int[srcLen];
        srcIds[0] = bosIdx;
        for (int i = 0; i < len; i++) {
            String ch = String.valueOf(lower.charAt(i));
            srcIds[i + 1] = charToIdx.getOrDefault(ch, padIdx);
        }
        srcIds[srcLen - 1] = eosIdx;

        int langId = targetLang.id;
        float attnScale = 1.0f / (float) Math.sqrt(headDim);

        // Предвычисляем ключи и значения входного слова один раз для всех шагов
        // генерации
        float[][][] keysIn = new float[layers][srcLen][dim];
        float[][][] valsIn = new float[layers][srcLen][dim];
        for (int l = 0; l < layers; l++) {
            for (int t = 0; t < srcLen; t++) {
                int tok = srcIds[t];
                for (int d = 0; d < dim; d++) {
                    keysIn[l][t][d] = inputKeys[langId][tok][l][d] + inputPos[t][l][d];
                    valsIn[l][t][d] = inputValues[langId][tok][l][d] + inputPos[t][l][d];
                }
            }
        }

        int[] generated = new int[context];
        generated[0] = bosIdx;
        int genLen = 1;
        StringBuilder sb = new StringBuilder();

        // Пошаговая авторегрессия до токена <EOS>
        for (int step = 0; step < context - 1; step++) {
            float[][] current = new float[genLen][dim];
            for (int t = 0; t < genLen; t++) {
                int tok = generated[t];
                for (int d = 0; d < dim; d++) {
                    current[t][d] = tgtEmb[langId][tok][d] + tgtPos[t][d];
                }
            }

            for (int l = 0; l < layers; l++) {
                // 1. Multi-Head Causal Self-Attention
                float[][] qS = matmul(current, qSelf[l]);
                float[][] kS = matmul(current, kSelf[l]);
                float[][] vS = matmul(current, vSelf[l]);
                float[][] selfOut = multiHeadAttention(qS, kS, vS, attnScale, true);
                addInPlace(current, selfOut);

                // 2. Multi-Head Cross-Attention
                float[][] qC = matmul(current, qCross[l]);
                float[][] crossOut = multiHeadAttention(qC, keysIn[l], valsIn[l], attnScale, false);
                addInPlace(current, crossOut);

                // 3. FFN с bias и LeakyReLU(0.1) (без LayerNorm)
                float[][] hidden = matmulAddBias(current, ffnW1[l], ffnB1[l]);
                leakyReluInPlace(hidden, 0.1f);
                float[][] ffnOut = matmulAddBias(hidden, ffnW2[l], ffnB2[l]);
                addInPlace(current, ffnOut);
            }

            // Классифицируем только последний токен current[genLen - 1]
            float[] lastHidden = current[genLen - 1];
            int bestIdx = 0;
            float bestLogit = Float.NEGATIVE_INFINITY;
            for (int v = 0; v < vocabSize; v++) {
                float sum = classifierB[v];
                for (int d = 0; d < dim; d++) {
                    sum += lastHidden[d] * classifier[d][v];
                }
                if (sum > bestLogit) {
                    bestLogit = sum;
                    bestIdx = v;
                }
            }

            if (bestIdx == eosIdx) {
                break;
            }
            generated[genLen++] = bestIdx;
            if (bestIdx != padIdx && bestIdx != bosIdx) {
                sb.append(vocab[bestIdx]);
            }
        }

        return capitalizeWords(sb.toString());
    }

    // ==================== МНОГОГОЛОВОЕ ВНИМАНИЕ И МАТЕМАТИКА ====================
    private float[][] multiHeadAttention(float[][] q, float[][] k, float[][] v, float scale, boolean causal) {
        int qLen = q.length;
        int kLen = k.length;
        float[][] out = new float[qLen][dim];
        float[] scores = new float[kLen];

        for (int h = 0; h < heads; h++) {
            int offset = h * headDim;
            for (int i = 0; i < qLen; i++) {
                int maxJ = causal ? i : (kLen - 1);
                float maxScore = Float.NEGATIVE_INFINITY;

                for (int j = 0; j <= maxJ; j++) {
                    float dot = 0f;
                    for (int d = 0; d < headDim; d++) {
                        dot += q[i][offset + d] * k[j][offset + d];
                    }
                    float s = dot * scale;
                    scores[j] = s;
                    if (s > maxScore)
                        maxScore = s;
                }

                float sumExp = 0f;
                for (int j = 0; j <= maxJ; j++) {
                    float e = (float) Math.exp(scores[j] - maxScore);
                    scores[j] = e;
                    sumExp += e;
                }

                float invSum = 1.0f / sumExp;
                for (int j = 0; j <= maxJ; j++) {
                    float w = scores[j] * invSum;
                    for (int d = 0; d < headDim; d++) {
                        out[i][offset + d] += w * v[j][offset + d];
                    }
                }
            }
        }
        return out;
    }

    private float[][] matmul(float[][] a, float[][] b) {
        int m = a.length, k = b.length, n = b[0].length;
        float[][] out = new float[m][n];
        for (int i = 0; i < m; i++) {
            for (int p = 0; p < k; p++) {
                float aip = a[i][p];
                for (int j = 0; j < n; j++) {
                    out[i][j] += aip * b[p][j];
                }
            }
        }
        return out;
    }

    private float[][] matmulAddBias(float[][] a, float[][] b, float[] bias) {
        int m = a.length, k = b.length, n = b[0].length;
        float[][] out = new float[m][n];
        for (int i = 0; i < m; i++) {
            System.arraycopy(bias, 0, out[i], 0, n);
            for (int p = 0; p < k; p++) {
                float aip = a[i][p];
                for (int j = 0; j < n; j++) {
                    out[i][j] += aip * b[p][j];
                }
            }
        }
        return out;
    }

    private void addInPlace(float[][] target, float[][] delta) {
        for (int i = 0; i < target.length; i++) {
            for (int j = 0; j < target[0].length; j++) {
                target[i][j] += delta[i][j];
            }
        }
    }

    private void leakyReluInPlace(float[][] m, float slope) {
        for (float[] row : m) {
            for (int i = 0; i < row.length; i++) {
                if (row[i] < 0f)
                    row[i] *= slope;
            }
        }
    }

    private static String capitalizeWords(String s) {
        if (s.isEmpty())
            return s;
        char[] chars = s.toCharArray();
        boolean capNext = true;
        for (int i = 0; i < chars.length; i++) {
            if (capNext && Character.isLetter(chars[i])) {
                chars[i] = Character.toUpperCase(chars[i]);
                capNext = false;
            } else if (chars[i] == '-' || chars[i] == ' ') {
                capNext = true;
            }
        }
        return new String(chars);
    }

    // ==================== ЧТЕНИЕ КВАНТОВАННЫХ ВЕСОВ ====================
    private float[] read1D(DataInputStream in, int d0) throws IOException {
        float[] arr = new float[d0];
        for (int i = 0; i < d0; i++)
            arr[i] = in.readByte() * invScale;
        return arr;
    }

    private float[][] read2D(DataInputStream in, int d0, int d1) throws IOException {
        float[][] arr = new float[d0][d1];
        for (int i = 0; i < d0; i++)
            arr[i] = read1D(in, d1);
        return arr;
    }

    private float[][][] read3D(DataInputStream in, int d0, int d1, int d2) throws IOException {
        float[][][] arr = new float[d0][d1][d2];
        for (int i = 0; i < d0; i++)
            arr[i] = read2D(in, d1, d2);
        return arr;
    }

    private float[][][][] read4D(DataInputStream in, int d0, int d1, int d2, int d3) throws IOException {
        float[][][][] arr = new float[d0][d1][d2][d3];
        for (int i = 0; i < d0; i++)
            arr[i] = read3D(in, d1, d2, d3);
        return arr;
    }
}