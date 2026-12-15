package com.translator.ui;

import android.content.Context;
import android.widget.ArrayAdapter;
import android.widget.Spinner;

final class LangSpinnerHelper {
    private LangSpinnerHelper() {
    }

    static void bind(Context context, Spinner source, Spinner target,
                     String sourceLang, String targetLang) {
        String[] labels = new String[]{"English", "Japanese"};
        String[] codes = new String[]{"en", "ja"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context,
                android.R.layout.simple_spinner_dropdown_item, labels);
        source.setAdapter(adapter);
        target.setAdapter(adapter);
        source.setSelection(indexOf(codes, sourceLang));
        target.setSelection(indexOf(codes, targetLang));
    }

    static String codeAt(int index) {
        return index == 1 ? "ja" : "en";
    }

    private static int indexOf(String[] codes, String lang) {
        if (lang != null && lang.startsWith("ja")) {
            return 1;
        }
        return 0;
    }
}
