package com.suring_fun.attender.generators;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java inference engine for a lightweight, quantized character-level Seq2Seq Transformer
 * model used to transliterate and localize English names into target languages.
 * <p>
 * The model reads quantized {@code int8} weights from the custom {@code TRS2} binary format
 * (exported by {@code translator_seq.py}) and dequantizes them into {@code float} arrays upon
 * initialization for fast zero-dependency CPU execution inside Minecraft.
 * <p>
 * Architecture highlights:
 * <ul>
 *   <li>Multi-head causal self-attention over the generated target prefix</li>
 *   <li>Multi-head cross-attention over precomputed source character key/value projections</li>
 *   <li>Bias-enabled Feed-Forward Network (FFN) with {@code LeakyReLU(0.1)} and ReZero-style
 *       residual connections (without LayerNorm)</li>
 * </ul>
 */
public class NameTranslatorSeq {

    /**
     * Supported target languages and their corresponding embedding indices in the {@code TRS2} model.
     */
    public enum Lang {
        /** English (US) — passthrough mode requiring no neural inference ({@code id = -1}). */
        EN_US(-1),
        /** Modern Russian ({@code ru_ru}), mapped to language index {@code 0}. */
        RU_RU(0),
        /** Pre-reform Russian orthography ({@code rpr}), mapped to language index {@code 1}. */
        RPR(1);

        /** Zero-based language tensor index in the binary model, or negative for passthrough. */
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

    // Dequantized model parameters (stored as float arrays for fast inference)
    /** Source character key projections per language: {@code [numLangs][vocab][layers][dim]}. */
    private final float[][][][] inputKeys;
    /** Source character value projections per language: {@code [numLangs][vocab][layers][dim]}. */
    private final float[][][][] inputValues;
    /** Positional embeddings added to source keys and values: {@code [context][layers][dim]}. */
    private final float[][][] inputPos;

    /** Target decoder token embeddings per language: {@code [numLangs][vocab][dim]}. */
    private final float[][][] tgtEmb;
    /** Target decoder positional embeddings: {@code [context][dim]}. */
    private final float[][] tgtPos;

    /** Causal self-attention query projection weights: {@code [layers][dim][dim]}. */
    private final float[][][] qSelf;
    /** Causal self-attention key projection weights: {@code [layers][dim][dim]}. */
    private final float[][][] kSelf;
    /** Causal self-attention value projection weights: {@code [layers][dim][dim]}. */
    private final float[][][] vSelf;
    /** Cross-attention query projection weights: {@code [layers][dim][dim]}. */
    private final float[][][] qCross;

    /** First FFN linear layer weights: {@code [layers][dim][dim * 2]}. */
    private final float[][][] ffnW1;
    /** First FFN linear layer biases: {@code [layers][dim * 2]}. */
    private final float[][] ffnB1;
    /** Second FFN linear layer weights: {@code [layers][dim * 2][dim]}. */
    private final float[][][] ffnW2;
    /** Second FFN linear layer biases: {@code [layers][dim]}. */
    private final float[][] ffnB2;

    /** Final vocabulary projection weights: {@code [dim][vocab]}. */
    private final float[][] classifier;
    /** Final vocabulary projection biases: {@code [vocab]}. */
    private final float[] classifierB;

    /**
     * Loads and initializes a quantized {@code TRS2} sequence-to-sequence model from the given stream.
     * <p>
     * Reads the binary header (magic bytes, dimensions, quantization scale), reconstructs the
     * character vocabulary, and dequantizes all {@code int8} weight tensors in the exact order
     * defined by {@code TranslatorSeq._ordered_tensors()}.
     *
     * @param stream an input stream pointing to a valid {@code TRS2} binary model file
     * @throws IOException if the stream cannot be read, ends prematurely, or lacks the {@code TRS2} header
     */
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

            // Reading order strictly matches _ordered_tensors() in translator_seq.py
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

    /**
     * Transliterates or localizes an English name into the specified target language using
     * greedy autoregressive decoding.
     * <p>
     * If {@code targetLang} is {@link Lang#EN_US}, the input is returned directly with standard
     * word capitalization. Otherwise, the name is lowercased, wrapped with {@code <BOS>} and
     * {@code <EOS>} tokens, truncated to {@code context - 2} characters, and decoded token by
     * token until {@code <EOS>} or the maximum context length is reached.
     *
     * @param englishName the source name in English (may contain spaces or hyphens)
     * @param targetLang  the target language to translate into
     * @return the capitalized localized name, or an empty string if {@code englishName} is null or empty
     */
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

        // Precompute source keys and values once across all autoregressive decoding steps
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

        // Step-by-step autoregressive generation until <EOS> token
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

                // 3. FFN with bias and LeakyReLU(0.1) (without LayerNorm)
                float[][] hidden = matmulAddBias(current, ffnW1[l], ffnB1[l]);
                leakyReluInPlace(hidden, 0.1f);
                float[][] ffnOut = matmulAddBias(hidden, ffnW2[l], ffnB2[l]);
                addInPlace(current, ffnOut);
            }

            // Classify only the last generated token state: current[genLen - 1]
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

    // ==================== MULTI-HEAD ATTENTION & MATRIX MATH ====================

    /**
     * Computes scaled dot-product multi-head attention across {@link #heads} attention heads.
     *
     * @param q      query matrix of shape {@code [qLen][dim]}
     * @param k      key matrix of shape {@code [kLen][dim]}
     * @param v      value matrix of shape {@code [kLen][dim]}
     * @param scale  scaling factor {@code 1 / sqrt(headDim)}
     * @param causal if {@code true}, applies a causal mask preventing queries at index {@code i}
     *               from attending to keys at index {@code j > i}
     * @return attention output matrix of shape {@code [qLen][dim]}
     */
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

    /**
     * Performs dense matrix multiplication {@code out = a * b}.
     *
     * @param a left matrix of shape {@code [m][k]}
     * @param b right matrix of shape {@code [k][n]}
     * @return product matrix of shape {@code [m][n]}
     */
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

    /**
     * Performs dense matrix multiplication with row-wise bias addition: {@code out = a * b + bias}.
     *
     * @param a    left matrix of shape {@code [m][k]}
     * @param b    right matrix of shape {@code [k][n]}
     * @param bias bias vector of length {@code n} added to each output row
     * @return result matrix of shape {@code [m][n]}
     */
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

    /**
     * Adds {@code delta} element-wise into {@code target} in place ({@code target += delta}).
     *
     * @param target accumulator matrix modified in place
     * @param delta  residual matrix to add
     */
    private void addInPlace(float[][] target, float[][] delta) {
        for (int i = 0; i < target.length; i++) {
            for (int j = 0; j < target[0].length; j++) {
                target[i][j] += delta[i][j];
            }
        }
    }

    /**
     * Applies the LeakyReLU activation function in place: {@code x = (x < 0) ? x * slope : x}.
     *
     * @param m     matrix modified in place
     * @param slope negative-slope multiplier (e.g., {@code 0.1f})
     */
    private void leakyReluInPlace(float[][] m, float slope) {
        for (float[] row : m) {
            for (int i = 0; i < row.length; i++) {
                if (row[i] < 0f)
                    row[i] *= slope;
            }
        }
    }

    /**
     * Capitalizes the first letter of each word separated by spaces or hyphens.
     *
     * @param s input string
     * @return string with title-cased word boundaries
     */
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

    // ==================== QUANTIZED WEIGHT DESERIALIZATION ====================

    /**
     * Reads a 1D array of signed {@code int8} weights and dequantizes them using {@link #invScale}.
     *
     * @param in input stream positioned at the tensor data
     * @param d0 dimension size
     * @return dequantized {@code float[d0]} array
     * @throws IOException if an I/O error or unexpected EOF occurs
     */
    private float[] read1D(DataInputStream in, int d0) throws IOException {
        float[] arr = new float[d0];
        for (int i = 0; i < d0; i++)
            arr[i] = in.readByte() * invScale;
        return arr;
    }

    /**
     * Reads a 2D tensor of signed {@code int8} weights and dequantizes it into {@code float[d0][d1]}.
     *
     * @param in input stream positioned at the tensor data
     * @param d0 outer dimension size
     * @param d1 inner dimension size
     * @return dequantized 2D float array
     * @throws IOException if an I/O error or unexpected EOF occurs
     */
    private float[][] read2D(DataInputStream in, int d0, int d1) throws IOException {
        float[][] arr = new float[d0][d1];
        for (int i = 0; i < d0; i++)
            arr[i] = read1D(in, d1);
        return arr;
    }

    /**
     * Reads a 3D tensor of signed {@code int8} weights and dequantizes it into {@code float[d0][d1][d2]}.
     *
     * @param in input stream positioned at the tensor data
     * @param d0 first dimension size
     * @param d1 second dimension size
     * @param d2 third dimension size
     * @return dequantized 3D float array
     * @throws IOException if an I/O error or unexpected EOF occurs
     */
    private float[][][] read3D(DataInputStream in, int d0, int d1, int d2) throws IOException {
        float[][][] arr = new float[d0][d1][d2];
        for (int i = 0; i < d0; i++)
            arr[i] = read2D(in, d1, d2);
        return arr;
    }

    /**
     * Reads a 4D tensor of signed {@code int8} weights and dequantizes it into {@code float[d0][d1][d2][d3]}.
     *
     * @param in input stream positioned at the tensor data
     * @param d0 first dimension size
     * @param d1 second dimension size
     * @param d2 third dimension size
     * @param d3 fourth dimension size
     * @return dequantized 4D float array
     * @throws IOException if an I/O error or unexpected EOF occurs
     */
    private float[][][][] read4D(DataInputStream in, int d0, int d1, int d2, int d3) throws IOException {
        float[][][][] arr = new float[d0][d1][d2][d3];
        for (int i = 0; i < d0; i++)
            arr[i] = read3D(in, d1, d2, d3);
        return arr;
    }
}