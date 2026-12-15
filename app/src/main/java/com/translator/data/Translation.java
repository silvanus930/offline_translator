package com.translator.data;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "translations")
public class Translation {
    @PrimaryKey(autoGenerate = true)
    public long id;

    public String sourceText;
    public String targetText;
    public String sourceLang;
    public String targetLang;
    public String modality; // text | voice | camera
    public long createdAt;

    public Translation() {
    }

    public Translation(String sourceText, String targetText, String sourceLang,
                       String targetLang, String modality) {
        this.sourceText = sourceText;
        this.targetText = targetText;
        this.sourceLang = sourceLang;
        this.targetLang = targetLang;
        this.modality = modality;
        this.createdAt = System.currentTimeMillis();
    }
}
