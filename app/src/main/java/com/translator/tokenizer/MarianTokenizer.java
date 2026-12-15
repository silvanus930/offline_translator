package com.translator.tokenizer;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Marian tokenization: SentencePiece segmentation + vocabulary ID mapping + special tokens.
 */
public final class MarianTokenizer implements AutoCloseable {
    private final SentencePiece sourceSpm;
    private final SentencePiece targetSpm;
    private final Vocabulary vocab;
    private final int padTokenId;
    private final int eosTokenId;
    private final int unkTokenId;
    private final int decoderStartTokenId;
    private final String sourceLangCode;
    private final String targetLangCode;
    private final boolean addLanguageCode;

    public static final class Config {
        public int padTokenId = 59513;
        public int eosTokenId = 0;
        public int unkTokenId = 1;
        public int decoderStartTokenId = 59513;
        public String sourceLangCode = "";
        public String targetLangCode = "";
        public boolean addLanguageCode = false;
    }

    public MarianTokenizer(File dir, Config config) throws IOException {
        File sourceSpmFile = firstExisting(dir, "source.spm", "source.model");
        File targetSpmFile = firstExisting(dir, "target.spm", "target.model");
        File vocabFile = firstExisting(dir, "vocab.json", "vocab.txt");
        if (sourceSpmFile == null || targetSpmFile == null || vocabFile == null) {
            throw new IOException("Missing tokenizer files in " + dir.getAbsolutePath());
        }
        this.sourceSpm = new SentencePiece(sourceSpmFile.getAbsolutePath());
        this.targetSpm = new SentencePiece(targetSpmFile.getAbsolutePath());
        this.vocab = Vocabulary.load(vocabFile);

        Config c = config == null ? loadConfig(dir) : config;
        this.padTokenId = c.padTokenId;
        this.eosTokenId = c.eosTokenId;
        this.unkTokenId = c.unkTokenId;
        this.decoderStartTokenId = c.decoderStartTokenId;
        this.sourceLangCode = c.sourceLangCode;
        this.targetLangCode = c.targetLangCode;
        this.addLanguageCode = c.addLanguageCode;
    }

    public static Config loadConfig(File dir) throws IOException {
        Config c = new Config();
        File gen = new File(dir, "generation_config.json");
        File cfg = new File(dir, "config.json");
        if (gen.exists()) {
            JSONObject o = readJson(gen);
            c.decoderStartTokenId = o.optInt("decoder_start_token_id", c.decoderStartTokenId);
            c.eosTokenId = o.optInt("eos_token_id", c.eosTokenId);
            c.padTokenId = o.optInt("pad_token_id", c.padTokenId);
        }
        if (cfg.exists()) {
            JSONObject o = readJson(cfg);
            c.decoderStartTokenId = o.optInt("decoder_start_token_id", c.decoderStartTokenId);
            c.eosTokenId = o.optInt("eos_token_id", c.eosTokenId);
            c.padTokenId = o.optInt("pad_token_id", c.padTokenId);
            c.unkTokenId = o.optInt("unk_token_id", c.unkTokenId);
            if (o.has("forced_bos_token_id")) {
                // Some exports use forced BOS; decoder_start still preferred for Marian.
            }
        }
        // Helsinki OPUS-MT often uses pad as decoder start; keep loaded values.
        return c;
    }

    public int getPadTokenId() {
        return padTokenId;
    }

    public int getEosTokenId() {
        return eosTokenId;
    }

    public int getUnkTokenId() {
        return unkTokenId;
    }

    public int getDecoderStartTokenId() {
        return decoderStartTokenId;
    }

    /**
     * Encode source text to Marian vocabulary IDs with EOS.
     */
    public int[] encodeSource(String text) {
        String prepared = text == null ? "" : text.trim();
        if (addLanguageCode && targetLangCode != null && !targetLangCode.isEmpty()) {
            prepared = ">>" + targetLangCode + "<< " + prepared;
        }
        String[] pieces = sourceSpm.encodeAsPieces(prepared);
        List<Integer> ids = new ArrayList<>(pieces.length + 1);
        for (String piece : pieces) {
            int id = vocab.idOf(piece);
            if (id < 0) {
                // Fallback: try SentencePiece id path if vocab aligns 1:1 (rare for Marian).
                id = unkTokenId;
            }
            ids.add(id);
        }
        ids.add(eosTokenId);
        return toArray(ids);
    }

    /**
     * Decode Marian vocabulary IDs to target text (strips special tokens).
     */
    public String decodeTarget(int[] ids) {
        if (ids == null || ids.length == 0) {
            return "";
        }
        List<Integer> spmIds = new ArrayList<>();
        // Prefer piece round-trip through target SPM when possible.
        StringBuilder piecesJoined = new StringBuilder();
        boolean usePieces = true;
        for (int id : ids) {
            if (id == eosTokenId || id == padTokenId || id < 0) {
                continue;
            }
            String piece = vocab.pieceOf(id);
            if (piece == null) {
                usePieces = false;
                break;
            }
            if ("</s>".equals(piece) || "<pad>".equals(piece) || "<unk>".equals(piece)) {
                continue;
            }
            piecesJoined.append(piece);
        }
        if (usePieces && piecesJoined.length() > 0) {
            // SentencePiece decode expects ids; reconstruct via target SPM piece join heuristic.
            return detokenizePieces(piecesJoined.toString());
        }
        // Fallback: map through target SPM if vocab ids match SPM piece ids (unusual).
        for (int id : ids) {
            if (id == eosTokenId || id == padTokenId) {
                continue;
            }
            spmIds.add(id);
        }
        return targetSpm.decode(toArray(spmIds));
    }

    /**
     * Decode using target SentencePiece after converting Marian ids to pieces then re-encoding.
     */
    public String decodeTargetViaSpm(int[] marianIds) {
        List<String> pieces = new ArrayList<>();
        for (int id : marianIds) {
            if (id == eosTokenId || id == padTokenId) {
                continue;
            }
            String piece = vocab.pieceOf(id);
            if (piece == null || "</s>".equals(piece) || "<pad>".equals(piece)) {
                continue;
            }
            pieces.add(piece);
        }
        // Join SentencePiece pieces: SentencePiece uses ▁ for spaces.
        StringBuilder sb = new StringBuilder();
        for (String p : pieces) {
            sb.append(p);
        }
        return detokenizePieces(sb.toString());
    }

    private static String detokenizePieces(String joined) {
        String s = joined.replace('▁', ' ').replace('\u2581', ' ');
        return s.replaceAll("\\s+", " ").trim();
    }

    @Override
    public void close() {
        sourceSpm.close();
        targetSpm.close();
    }

    private static File firstExisting(File dir, String... names) {
        for (String n : names) {
            File f = new File(dir, n);
            if (f.exists() && f.isFile()) {
                return f;
            }
        }
        return null;
    }

    private static JSONObject readJson(File file) throws IOException {
        byte[] bytes;
        try (FileInputStream in = new FileInputStream(file)) {
            bytes = new byte[(int) file.length()];
            int off = 0;
            while (off < bytes.length) {
                int n = in.read(bytes, off, bytes.length - off);
                if (n < 0) {
                    break;
                }
                off += n;
            }
        }
        try {
            return new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IOException("Invalid JSON: " + file, e);
        }
    }

    private static int[] toArray(List<Integer> list) {
        int[] a = new int[list.size()];
        for (int i = 0; i < list.size(); i++) {
            a[i] = list.get(i);
        }
        return a;
    }
}
