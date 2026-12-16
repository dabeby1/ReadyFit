package com.example.readyfit;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.List;

/** Loads a compact, recent feedback summary for the monthly-plan prompt. */
public class MonthlyFeedbackProvider {
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final FirebaseAuth auth = FirebaseAuth.getInstance();

    public interface FeedbackCallback {
        void onSuccess(FeedbackSummary summary);
        void onFailure(String error);
    }

    public static class FeedbackSummary {
        public final String summaryText;
        public final String latestFeedbackId;
        public final boolean hasPain;
        public final boolean recoveryPending;
        public final List<String> painExercises;
        public final int feedbackCount;

        FeedbackSummary(String summaryText, String latestFeedbackId, boolean hasPain,
                        boolean recoveryPending,
                        List<String> painExercises, int feedbackCount) {
            this.summaryText = summaryText;
            this.latestFeedbackId = latestFeedbackId;
            this.hasPain = hasPain;
            this.recoveryPending = recoveryPending;
            this.painExercises = painExercises;
            this.feedbackCount = feedbackCount;
        }
    }

    public void loadLatestFeedback(FeedbackCallback callback) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            callback.onFailure("המשתמש לא מחובר");
            return;
        }

        db.collection("users").document(user.getUid()).collection("workoutFeedback")
                // Keep the same indexed field as the existing analyzer and include older feedback.
                .orderBy("date", Query.Direction.DESCENDING).limit(10).get()
                .addOnSuccessListener(snapshot -> {
                    List<String> lines = new ArrayList<>();
                    List<String> painExercises = new ArrayList<>();
                    String latestId = "";
                    boolean latestFeedbackHasPain = false;
                    boolean firstFeedback = true;

                    for (QueryDocumentSnapshot document : snapshot) {
                        if (latestId.isEmpty()) latestId = document.getId();
                        String exercise = safe(document.getString("exercise"), "תרגיל לא ידוע");
                        String difficulty = safe(document.getString("difficulty"), "לא צוין");
                        boolean pain = Boolean.TRUE.equals(document.getBoolean("pain"));
                        if (firstFeedback) {
                            latestFeedbackHasPain = pain;
                            firstFeedback = false;
                        }
                        String date = safe(document.getString("dateText"), "");
                        lines.add("תרגיל: " + exercise + ", קושי: " + difficulty
                                + (date.isEmpty() ? "" : ", תאריך: " + date)
                                + (pain ? ", דווח כאב" : ", ללא כאב"));
                        if (pain) {
                            if (!painExercises.contains(exercise)) painExercises.add(exercise);
                        }
                    }

                    String summary = lines.isEmpty()
                            ? "אין עדיין משובים מאימונים קודמים."
                            : String.join("\n", lines);
                    boolean feedbackPain = latestFeedbackHasPain;
                    String finalLatestId = latestId;
                    db.collection("users").document(user.getUid()).get()
                            .addOnSuccessListener(profile -> {
                                boolean currentlyActive = feedbackPain;
                                boolean recoveryPending = false;
                                Object statusValue = profile.get("monthlyPainStatus");
                                if (statusValue instanceof java.util.Map<?, ?>) {
                                    java.util.Map<?, ?> status = (java.util.Map<?, ?>) statusValue;
                                    Object activeValue = status.get("active");
                                    Object recoveryValue = status.get("recoveryPending");
                                    if (activeValue instanceof Boolean) currentlyActive = (Boolean) activeValue;
                                    recoveryPending = Boolean.TRUE.equals(recoveryValue);
                                }
                                callback.onSuccess(new FeedbackSummary(summary, finalLatestId,
                                        currentlyActive, recoveryPending, painExercises, lines.size()));
                            })
                            .addOnFailureListener(e -> callback.onFailure(
                                    e.getMessage() == null ? "טעינת מצב הבטיחות נכשלה" : e.getMessage()));
                })
                .addOnFailureListener(e -> callback.onFailure(
                        e.getMessage() == null ? "טעינת המשובים נכשלה" : e.getMessage()));
    }

    private static String safe(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }
}
