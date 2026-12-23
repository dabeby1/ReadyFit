package com.example.readyfit;

import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/** Presents saved workout feedback in a recyclable list. */
public final class WorkoutFeedbackAdapter extends RecyclerView.Adapter<WorkoutFeedbackAdapter.FeedbackHolder> {
    private final List<FeedbackItem> items = new ArrayList<>();
    private final WorkoutHistoryActivity activity;

    public WorkoutFeedbackAdapter(WorkoutHistoryActivity activity) {
        this.activity = activity;
    }

    public void submitItems(List<FeedbackItem> newItems) {
        items.clear();
        if (newItems != null) items.addAll(newItems);
        notifyDataSetChanged();
    }

    @NonNull @Override
    public FeedbackHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LinearLayout card = new LinearLayout(parent.getContext());
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        card.setPadding(pad, pad, pad, pad);
        card.setBackgroundResource(R.drawable.home_card);
        RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(12);
        card.setLayoutParams(params);
        return new FeedbackHolder(card);
    }

    @Override public void onBindViewHolder(@NonNull FeedbackHolder holder, int position) {
        FeedbackItem item = items.get(position);
        LinearLayout card = holder.card;
        card.removeAllViews();
        addText(card, item.exercise, 19, Color.WHITE);
        addText(card, item.date, 14, Color.LTGRAY);
        addText(card, "רמת קושי: " + item.difficulty, 16, activity.getColor(R.color.rf_accent));
        addText(card, item.pain ? "⚠ דווח כאב" : "✓ לא דווח כאב", 16,
                activity.getColor(item.pain ? R.color.rf_danger : R.color.rf_accent));
    }

    @Override public int getItemCount() { return items.size(); }

    private void addText(LinearLayout card, String text, int size, int color) {
        TextView view = new TextView(card.getContext());
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.END);
        int pad = dp(4);
        view.setPadding(0, pad, 0, pad);
        card.addView(view);
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    static final class FeedbackItem {
        final String exercise, difficulty, date;
        final boolean pain;
        FeedbackItem(String exercise, String difficulty, boolean pain, String date) {
            this.exercise = exercise == null ? "תרגיל ללא שם" : exercise;
            this.difficulty = difficulty == null ? "לא צוין" : difficulty;
            this.pain = pain;
            this.date = date == null ? "תאריך לא זמין" : date;
        }
    }

    static final class FeedbackHolder extends RecyclerView.ViewHolder {
        final LinearLayout card;
        FeedbackHolder(LinearLayout card) { super(card); this.card = card; }
    }
}
