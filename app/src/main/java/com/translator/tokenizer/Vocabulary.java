package com.translator.tokenizer;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Marian / Hugging Face vocabulary mapping (piece -> id and reverse).
 * Raw SentencePiece IDs are not always Marian vocabulary IDs.
 */
public final class Vocabulary {
    private final Map<String, Integer> pieceToId = new HashMap<>();
    private final Map<Integer, String> idToPiece = new HashMap<>();

    public static Vocabulary load(File vocabJson) throws IOException {
        byte[] bytes;
        try (FileInputStream in = new FileInputStream(vocabJson)) {
            bytes = new byte[(int) vocabJson.length()];
            int off = 0;
            while (off < bytes.length) {
                int n = in.read(bytes, off, bytes.length - off);
                if (n < 0) {
                    break;
                }
                off += n;
            }
        }
        String raw = new String(bytes, StandardCharsets.UTF_8).trim();
        Vocabulary v = new Vocabulary();
        try {
            if (raw.startsWith("{")) {
                JSONObject obj = new JSONObject(raw);
                Iterator<String> keys = obj.keys();
                while (keys.hasNext()) {
                    String piece = keys.next();
                    int id = obj.getInt(piece);
                    v.pieceToId.put(piece, id);
                    v.idToPiece.put(id, piece);
                }
            } else if (raw.startsWith("[")) {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    String piece = arr.getString(i);
                    v.pieceToId.put(piece, i);
                    v.idToPiece.put(i, piece);
                }
            } else {
                throw new IOException("Unsupported vocab.json format");
            }
        } catch (JSONException e) {
            throw new IOException("Invalid vocab.json", e);
        }
        return v;
    }

    public int size() {
        return pieceToId.size();
    }

    public int idOf(String piece) {
        Integer id = pieceToId.get(piece);
        return id == null ? -1 : id;
    }

    public String pieceOf(int id) {
        return idToPiece.get(id);
    }

    public boolean containsPiece(String piece) {
        return pieceToId.containsKey(piece);
    }
}
