package com.translator.data;

import android.content.Context;

import androidx.lifecycle.LiveData;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class TranslationRepository {
    private final TranslationDao dao;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    public TranslationRepository(Context context) {
        this.dao = AppDatabase.get(context).translationDao();
    }

    public LiveData<List<Translation>> observeHistory() {
        return dao.observeAll();
    }

    public void save(Translation translation) {
        io.execute(() -> dao.insert(translation));
    }

    public void clear() {
        io.execute(dao::clearAll);
    }

    public void shutdown() {
        io.shutdownNow();
    }
}
