package com.example.readyfit;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;

/** Firestore access for monthly plans, completion markers and pain status. */
public class MonthlyPlanManager {
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final FirebaseAuth auth = FirebaseAuth.getInstance();

    public interface PlanCallback {
        void onSuccess(MonthlyWorkoutPlan plan);
        void onFailure(String error);
    }

    public interface DatesCallback {
        void onSuccess(Set<String> dates);
        void onFailure(String error);
    }

    public interface ActionCallback {
        void onSuccess();
        void onFailure(String error);
    }

    public static String currentPlanId() {
        return new SimpleDateFormat("yyyy-MM", Locale.US).format(new Date());
    }

    public void loadPlan(String planId, PlanCallback callback) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) { callback.onFailure("המשתמש לא מחובר"); return; }
        db.collection("users").document(user.getUid()).get().addOnSuccessListener(document -> {
                    if (!document.exists()) { callback.onSuccess(null); return; }
                    MonthlyWorkoutPlan plan = document.get("monthlyPlan", MonthlyWorkoutPlan.class);
                    if (plan != null && !planId.equals(plan.planId)) plan = null;
                    if (plan == null || !plan.isValid()) {
                        if (plan == null) callback.onSuccess(null);
                        else callback.onFailure("התוכנית השמורה אינה תקינה");
                    } else {
                        callback.onSuccess(plan);
                    }
                }).addOnFailureListener(e -> callback.onFailure(message(e)));
    }

    public void savePlan(MonthlyWorkoutPlan plan, ActionCallback callback) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) { callback.onFailure("המשתמש לא מחובר"); return; }
        if (plan == null || !plan.isValid()) { callback.onFailure("התוכנית שנוצרה אינה תקינה"); return; }
        Map<String, Object> data = new HashMap<>();
        data.put("monthlyPlan", plan);
        db.collection("users").document(user.getUid()).set(data, SetOptions.merge())
                .addOnSuccessListener(unused -> callback.onSuccess())
                .addOnFailureListener(e -> callback.onFailure(message(e)));
    }

    public void loadCompletedDates(String planId, DatesCallback callback) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) { callback.onFailure("המשתמש לא מחובר"); return; }
        db.collection("users").document(user.getUid()).get().addOnSuccessListener(document -> {
            Set<String> dates = new HashSet<>();
            Object value = document.get("monthlyCompletedDates");
            if (value instanceof List<?>) {
                for (Object item : (List<?>) value) if (item instanceof String) dates.add((String) item);
            }
            callback.onSuccess(dates);
        }).addOnFailureListener(e -> callback.onFailure(message(e)));
    }

    public void markWorkoutCompleted(String planId, String date, String workoutId) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || planId == null || date == null) return;
        Map<String, Object> data = new HashMap<>();
        data.put("monthlyCompletedDates", FieldValue.arrayUnion(date));
        db.collection("users").document(user.getUid()).set(data, SetOptions.merge());
    }

    public void setPainStatus(boolean active, boolean recoveryPending, ActionCallback callback) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) { callback.onFailure("המשתמש לא מחובר"); return; }
        HashMap<String, Object> status = new HashMap<>();
        status.put("active", active);
        status.put("recoveryPending", recoveryPending);
        status.put("updatedAt", FieldValue.serverTimestamp());
        Map<String, Object> data = new HashMap<>();
        data.put("monthlyPainStatus", status);
        db.collection("users").document(user.getUid()).set(data, SetOptions.merge())
                .addOnSuccessListener(unused -> callback.onSuccess())
                .addOnFailureListener(e -> callback.onFailure(message(e)));
    }

    private static String message(Exception e) {
        return e.getMessage() == null ? "הפעולה מול Firebase נכשלה" : e.getMessage();
    }
}
