package com.translator.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.translator.R;
import com.translator.TranslatorApp;
import com.translator.data.Translation;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class HistoryFragment extends Fragment {
    private HistoryAdapter adapter;
    private TextView empty;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_history, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        TranslatorApp app = (TranslatorApp) requireActivity().getApplication();
        empty = view.findViewById(R.id.emptyHistory);
        RecyclerView list = view.findViewById(R.id.historyList);
        adapter = new HistoryAdapter();
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);

        view.findViewById(R.id.btnClearHistory).setOnClickListener(v -> app.getRepository().clear());

        app.getRepository().observeHistory().observe(getViewLifecycleOwner(), items -> {
            adapter.submit(items == null ? new ArrayList<>() : items);
            empty.setVisibility(items == null || items.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    private static final class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.Holder> {
        private final List<Translation> data = new ArrayList<>();
        private final DateFormat fmt = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);

        void submit(List<Translation> items) {
            data.clear();
            data.addAll(items);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_history, parent, false);
            return new Holder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            Translation t = data.get(position);
            holder.meta.setText(t.modality + " · " + t.sourceLang + "→" + t.targetLang + " · "
                    + fmt.format(new Date(t.createdAt)));
            holder.source.setText(t.sourceText);
            holder.target.setText(t.targetText);
        }

        @Override
        public int getItemCount() {
            return data.size();
        }

        static final class Holder extends RecyclerView.ViewHolder {
            final TextView meta;
            final TextView source;
            final TextView target;

            Holder(@NonNull View itemView) {
                super(itemView);
                meta = itemView.findViewById(R.id.meta);
                source = itemView.findViewById(R.id.source);
                target = itemView.findViewById(R.id.target);
            }
        }
    }
}
