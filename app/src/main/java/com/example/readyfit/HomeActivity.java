package com.example.readyfit;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class HomeActivity extends AppCompatActivity {
    private ImageView imgUnit;
    private TextView txtTargetUnit, txtAge, txtWeight, txtRunTime;
    private TextView txtWorkoutTitle, txtWorkoutDescription, txtWorkoutDuration;
    private TextView txtAnalysisTitle, txtAnalysisExplanation, txtPlanStatus;
    private LinearLayout monthlyPlanContainer;
    private Button btnStartWorkout, btnPainResolved;
    private FirebaseAuth auth;
    private FirebaseFirestore db;
    private final MonthlyPlanManager planManager = new MonthlyPlanManager();
    private final MonthlyFeedbackProvider feedbackProvider = new MonthlyFeedbackProvider();
    private final MonthlyPlanAiGenerator aiGenerator = new MonthlyPlanAiGenerator();

    private String currentTargetUnit = "לא נבחר";
    private String currentAge = "";
    private String currentWeight = "";
    private String currentHeight = "";
    private String currentRunTime = "10:00";
    private boolean userDataLoaded;
    private boolean feedbackLoaded;
    private boolean loadingPlan;
    private boolean painActive;
    private MonthlyFeedbackProvider.FeedbackSummary feedbackSummary;
    private MonthlyWorkoutPlan currentPlan;
    private MonthlyWorkoutPlan.DailyWorkout todayWorkout;
    private Set<String> completedDates = new HashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);

        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
        imgUnit = findViewById(R.id.imgUnit);
        txtTargetUnit = findViewById(R.id.txtTargetUnit);
        txtAge = findViewById(R.id.txtAge);
        txtWeight = findViewById(R.id.txtWeight);
        txtRunTime = findViewById(R.id.txtRunTime);
        txtWorkoutTitle = findViewById(R.id.txtWorkoutTitle);
        txtWorkoutDescription = findViewById(R.id.txtWorkoutDescription);
        txtWorkoutDuration = findViewById(R.id.txtWorkoutDuration);
        txtAnalysisTitle = findViewById(R.id.txtAnalysisTitle);
        txtAnalysisExplanation = findViewById(R.id.txtAnalysisExplanation);
        txtPlanStatus = findViewById(R.id.txtPlanStatus);
        monthlyPlanContainer = findViewById(R.id.monthlyPlanContainer);
        btnStartWorkout = findViewById(R.id.btnStartWorkout);
        btnPainResolved = findViewById(R.id.btnPainResolved);

        btnStartWorkout.setEnabled(false);
        btnStartWorkout.setOnClickListener(v -> startTodayWorkout());
        findViewById(R.id.btnSettings).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        findViewById(R.id.btnWorkoutHistory).setOnClickListener(v ->
                startActivity(new Intent(this, WorkoutHistoryActivity.class)));
        btnPainResolved.setOnClickListener(v -> confirmPainResolved());
        requestNotificationPermission();
    }

    @Override
    protected void onResume() {
        super.onResume();
        WorkoutReminderScheduler.scheduleDailyReminders(this);
        loadHomeData();
    }

    private void loadHomeData() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "יש להתחבר מחדש", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }

        userDataLoaded = false;
        feedbackLoaded = false;
        loadingPlan = false;
        currentPlan = null;
        todayWorkout = null;
        completedDates.clear();
        btnStartWorkout.setEnabled(false);
        txtPlanStatus.setText("טוען את התוכנית החודשית...");
        monthlyPlanContainer.removeAllViews();
        btnPainResolved.setVisibility(View.GONE);

        loadUserData(user.getUid());
        loadFeedbackAnalysis();
        feedbackProvider.loadLatestFeedback(new MonthlyFeedbackProvider.FeedbackCallback() {
            @Override public void onSuccess(MonthlyFeedbackProvider.FeedbackSummary summary) {
                feedbackSummary = summary;
                feedbackLoaded = true;
                painActive = summary.hasPain;
                if (painActive) {
                    txtAnalysisTitle.setText("דווח כאב באימון האחרון — עצור ובדוק לפני חזרה");
                }
                maybeLoadPlan();
            }

            @Override public void onFailure(String error) {
                txtPlanStatus.setText("לא ניתן להתאים את התוכנית בלי המשובים: " + friendlyError(error));
                feedbackLoaded = false;
            }
        });
    }

    private void loadFeedbackAnalysis() {
        WorkoutFeedbackAnalyzer.analyzeLatestFeedback(new WorkoutFeedbackAnalyzer.AnalysisCallback() {
            @Override public void onSuccess(String recommendation, String explanation) {
                if (!painActive) txtAnalysisTitle.setText(recommendation);
                txtAnalysisExplanation.setText(explanation);
            }

            @Override public void onFailure(String error) {
                txtAnalysisTitle.setText("המשובים עדיין לא זמינים");
                txtAnalysisExplanation.setText("אפשר לפתוח את היסטוריית האימונים ולבדוק אם המשוב האחרון נשמר.");
            }
        });
    }

    private void loadUserData(String uid) {
        db.collection("users").document(uid).get()
                .addOnSuccessListener(document -> {
                    if (document.exists()) {
                        currentAge = value(document, "age", "");
                        currentWeight = value(document, "weight", "");
                        currentHeight = value(document, "height", "");
                        currentRunTime = value(document, "runTime", "10:00");
                        currentTargetUnit = value(document, "targetUnit", "לא נבחר");
                        txtAge.setText("גיל\n" + (currentAge.isEmpty() ? "--" : currentAge));
                        txtWeight.setText("משקל\n" + (currentWeight.isEmpty() ? "--" : currentWeight + " ק״ג"));
                        txtRunTime.setText("2 ק״מ\n" + currentRunTime);
                        txtTargetUnit.setText(currentTargetUnit);
                        setUnitImage(currentTargetUnit);
                    }
                    userDataLoaded = true;
                    maybeLoadPlan();
                })
                .addOnFailureListener(e -> {
                    txtPlanStatus.setText("לא הצלחנו לטעון את נתוני הפרופיל: " + errorMessage(e));
                    userDataLoaded = false;
                });
    }

    private void maybeLoadPlan() {
        if (!userDataLoaded || !feedbackLoaded || loadingPlan) return;
        loadingPlan = true;
        String planId = MonthlyPlanManager.currentPlanId();
        planManager.loadPlan(planId, new MonthlyPlanManager.PlanCallback() {
            @Override public void onSuccess(MonthlyWorkoutPlan plan) {
                if (painActive) {
                    btnPainResolved.setVisibility(View.VISIBLE);
                    if (plan == null) {
                        txtPlanStatus.setText("לא תיווצר תוכנית חדשה עד לבירור דיווח הכאב.");
                        renderPlan(null);
                    } else {
                        loadCompletionAndRender(plan);
                    }
                    loadingPlan = false;
                    return;
                }
                if (plan == null) {
                    generatePlan(null, new HashSet<>());
                } else {
                    planManager.loadCompletedDates(plan.planId, new MonthlyPlanManager.DatesCallback() {
                        @Override public void onSuccess(Set<String> dates) {
                            completedDates = dates;
                            if (feedbackSummary.latestFeedbackId.equals(plan.lastFeedbackId)
                                    && plan.generatorVersion >= MonthlyPlanAiGenerator.CURRENT_VERSION) {
                                currentPlan = plan;
                                renderPlan(plan);
                                loadingPlan = false;
                            } else {
                                currentPlan = plan;
                                renderPlan(plan);
                                generatePlan(plan, dates);
                            }
                        }
                        @Override public void onFailure(String error) {
                            currentPlan = plan;
                            renderPlan(plan);
                            txtPlanStatus.setText("התוכנית נטענה, אך לא הצלחנו לטעון סימוני השלמה: " + error);
                            loadingPlan = false;
                        }
                    });
                }
            }
            @Override public void onFailure(String error) {
                txtPlanStatus.setText("טעינת התוכנית נכשלה: " + error);
                loadingPlan = false;
            }
        });
    }

    private void loadCompletionAndRender(MonthlyWorkoutPlan plan) {
        planManager.loadCompletedDates(plan.planId, new MonthlyPlanManager.DatesCallback() {
            @Override public void onSuccess(Set<String> dates) {
                completedDates = dates;
                currentPlan = plan;
                renderPlan(plan);
            }
            @Override public void onFailure(String error) {
                currentPlan = plan;
                renderPlan(plan);
                txtPlanStatus.setText("התוכנית נטענה. לא הצלחנו לטעון את סימוני ההשלמה.");
            }
        });
    }

    private void generatePlan(MonthlyWorkoutPlan existing, Set<String> completed) {
        txtPlanStatus.setText(existing == null
                ? "ה-AI בונה תוכנית אימונים ל-30 ימים..."
                : "מעדכן את האימונים העתידיים לפי המשוב החדש...");
        btnStartWorkout.setEnabled(false);
        aiGenerator.generateMonthlyPlan(currentAge, currentWeight, currentHeight,
                currentRunTime, currentTargetUnit, feedbackSummary, existing, completed,
                new MonthlyPlanAiGenerator.PlanCallback() {
                    @Override public void onSuccess(MonthlyWorkoutPlan plan) {
                        planManager.savePlan(plan, new MonthlyPlanManager.ActionCallback() {
                            @Override public void onSuccess() {
                                currentPlan = plan;
                                completedDates = completed;
                                loadingPlan = false;
                                renderPlan(plan);
                                Toast.makeText(HomeActivity.this,
                                        existing == null ? "התוכנית החודשית נוצרה ונשמרה" : "האימונים העתידיים עודכנו לפי המשוב",
                                        Toast.LENGTH_LONG).show();
                            }
                            @Override public void onFailure(String error) {
                                loadingPlan = false;
                                if (existing != null) {
                                    currentPlan = existing;
                                    completedDates = completed;
                                    renderPlan(existing);
                                    txtPlanStatus.setText("עדכון התוכנית לא נשמר; התוכנית הקודמת נשארה זמינה. " + error);
                                } else {
                                    txtPlanStatus.setText("התוכנית נוצרה אך לא נשמרה: " + error);
                                }
                            }
                        });
                    }
                    @Override public void onFailure(String error) {
                        loadingPlan = false;
                        if (existing != null) {
                            currentPlan = existing;
                            completedDates = completed;
                            renderPlan(existing);
                            txtPlanStatus.setText("לא הצלחנו לעדכן את האימונים; התוכנית הקודמת נשארה זמינה. " + error);
                        } else {
                            txtPlanStatus.setText("לא הצלחנו ליצור את התוכנית: " + error);
                        }
                        Toast.makeText(HomeActivity.this, error, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void renderPlan(MonthlyWorkoutPlan plan) {
        monthlyPlanContainer.removeAllViews();
        todayWorkout = null;
        if (plan == null) {
            txtWorkoutTitle.setText(painActive ? "האימון מושהה" : "התוכנית עדיין לא זמינה");
            txtWorkoutDescription.setText(painActive ? "יש לברר את דיווח הכאב לפני חזרה לאימון." : "התוכנית תופיע כאן לאחר יצירתה.");
            txtWorkoutDuration.setText("");
            btnStartWorkout.setEnabled(false);
            return;
        }

        String today = todayDate();
        int finished = 0;
        int missed = 0;
        for (MonthlyWorkoutPlan.DailyWorkout workout : plan.workouts) {
            if (workout.date.equals(today)) todayWorkout = workout;
            if (completedDates.contains(workout.date)) finished++;
            else if (workout.date.compareTo(today) < 0) missed++;
            addWorkoutRow(workout, today);
        }
        String planSummary = plan.summary == null || plan.summary.trim().isEmpty()
                ? "" : "\n" + plan.summary;
        txtPlanStatus.setText("30 ימים • " + finished + " הושלמו • " + missed + " הוחמצו" + planSummary
                + (painActive ? "\nהאימונים מושהים בגלל דיווח כאב." : ""));

        if (todayWorkout == null) {
            txtWorkoutTitle.setText("אין אימון בתוכנית להיום");
            txtWorkoutDescription.setText("בדוק את לוח האימונים החודשי.");
            txtWorkoutDuration.setText("");
        } else {
            txtWorkoutTitle.setText(todayWorkout.title);
            txtWorkoutDescription.setText(todayWorkout.description);
            txtWorkoutDuration.setText(todayWorkout.restDay ? "יום התאוששות" : "משך משוער: " + todayWorkout.duration);
        }
        btnStartWorkout.setText(todayWorkout != null && todayWorkout.restDay ? "היום יום התאוששות" : "התחל את אימון היום");
        btnStartWorkout.setEnabled(todayWorkout != null && !todayWorkout.restDay && !painActive
                && !completedDates.contains(today));
        btnPainResolved.setVisibility(painActive ? View.VISIBLE : View.GONE);
    }

    private void addWorkoutRow(MonthlyWorkoutPlan.DailyWorkout workout, String today) {
        boolean completed = completedDates.contains(workout.date);
        String state;
        if (completed) state = "✓ הושלם";
        else if (workout.date.equals(today)) state = "היום";
        else if (workout.date.compareTo(today) < 0) state = "⚠ לא הושלם";
        else state = "🔒 צפוי";

        Button row = new Button(this);
        row.setAllCaps(false);
        row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        row.setText(state + "   " + displayDate(workout.date) + "\n" + workout.title);
        row.setTextColor(0xFFFFFFFF);
        row.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                completed ? 0xFF46533A : workout.date.equals(today) ? 0xFF657D39 : 0xFF30352C));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, 0, dp(7));
        monthlyPlanContainer.addView(row, params);
        row.setOnClickListener(v -> showWorkoutDetails(workout, today));
    }

    private void showWorkoutDetails(MonthlyWorkoutPlan.DailyWorkout workout, String today) {
        StringBuilder details = new StringBuilder(workout.description)
                .append("\n\n").append(workout.restDay ? "יום מנוחה" : "משך: " + workout.duration)
                .append(" • רמה: ").append(workout.difficulty).append("\n\n");
        for (String exercise : workout.exercises) details.append("• ").append(exercise).append("\n");
        boolean canStart = workout.date.equals(today) && !workout.restDay && !painActive
                && !completedDates.contains(workout.date);
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(displayDate(workout.date) + " — " + workout.title)
                .setMessage(details.toString())
                .setNegativeButton("סגור", null);
        if (canStart) dialog.setPositiveButton("התחל אימון", (d, w) -> startWorkout(workout));
        else if (workout.date.compareTo(today) > 0) {
            dialog.setPositiveButton("הבנתי", null);
        }
        dialog.show();
    }

    private void startTodayWorkout() {
        if (todayWorkout != null) startWorkout(todayWorkout);
    }

    private void startWorkout(MonthlyWorkoutPlan.DailyWorkout workout) {
        if (painActive || workout.restDay) return;
        Intent intent = new Intent(this, WorkoutActivity.class);
        intent.putExtra("workoutTitle", workout.title);
        intent.putExtra("workoutDescription", workout.description);
        intent.putExtra("workoutDuration", workout.duration);
        intent.putExtra("workoutLevel", workout.difficulty);
        intent.putExtra("workoutPlanId", currentPlan.planId);
        intent.putExtra("workoutDate", workout.date);
        intent.putStringArrayListExtra("workoutExercises", new ArrayList<>(workout.exercises));
        startActivity(intent);
    }

    private void confirmPainResolved() {
        new AlertDialog.Builder(this)
                .setTitle("הכאב חלף?")
                .setMessage("אשר רק אם הכאב חלף. נבקש מה-AI לבנות חזרה הדרגתית; חזרה לעומס מלא דורשת הערכה מתאימה.")
                .setNegativeButton("עדיין לא", null)
                .setPositiveButton("הכאב חלף", (dialog, which) -> {
                    btnPainResolved.setEnabled(false);
                    planManager.setPainStatus(false, true, new MonthlyPlanManager.ActionCallback() {
                        @Override public void onSuccess() { loadHomeData(); }
                        @Override public void onFailure(String error) {
                            btnPainResolved.setEnabled(true);
                            Toast.makeText(HomeActivity.this, "לא הצלחנו לעדכן את מצב הכאב: " + error,
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                }).show();
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 100);
        }
    }

    private void setUnitImage(String unit) {
        if (unit.contains("שייטת")) imgUnit.setImageResource(R.drawable.shayetet);
        else if (unit.contains("מטכ")) imgUnit.setImageResource(R.drawable.matkal);
        else if (unit.contains("שלדג")) imgUnit.setImageResource(R.drawable.shaldag);
        else if (unit.contains("קומנדו")) imgUnit.setImageResource(R.drawable.commando);
    }

    private static String value(DocumentSnapshot document, String key, String fallback) {
        Object value = document.get(key);
        return value == null ? fallback : String.valueOf(value);
    }

    private static String todayDate() { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()); }
    private static String displayDate(String iso) {
        try {
            Date date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso);
            return new SimpleDateFormat("dd/MM", Locale.getDefault()).format(date);
        } catch (Exception e) { return iso; }
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private static String errorMessage(Exception e) { return e.getMessage() == null ? "שגיאה לא ידועה" : e.getMessage(); }
    private static String friendlyError(String error) {
        if (error != null && error.contains("PERMISSION_DENIED")) {
            return "אין הרשאה לקריאת משובי האימונים בחשבון Firebase.";
        }
        return error == null || error.trim().isEmpty() ? "שגיאה זמנית" : error;
    }
}
