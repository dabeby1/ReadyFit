
package com.example.readyfit;

import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import java.util.ArrayList;
import java.util.List;

public class WorkoutHistoryActivity extends AppCompatActivity {

    private RecyclerView historyContainer;
    private WorkoutFeedbackAdapter historyAdapter;
    private TextView txtWorkoutCount;
    private TextView txtStatus;

    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_workout_history);

        db = FirebaseFirestore.getInstance();

        historyContainer = findViewById(R.id.historyContainer);
        historyContainer.setLayoutManager(new LinearLayoutManager(this));
        historyAdapter = new WorkoutFeedbackAdapter(this);
        historyContainer.setAdapter(historyAdapter);
        txtWorkoutCount = findViewById(R.id.txtWorkoutCount);
        txtStatus = findViewById(R.id.txtStatus);

        Button btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        loadHistory();
    }

    private void loadHistory() {

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();

        if (user == null) {
            txtStatus.setText("יש להתחבר מחדש");
            return;
        }

        txtStatus.setText("טוען את היסטוריית האימונים...");

        db.collection("users")
                .document(user.getUid())
                .collection("workoutFeedback")
                .orderBy("date", Query.Direction.DESCENDING)
                .get()
                .addOnSuccessListener(snapshot -> {

                    List<WorkoutFeedbackAdapter.FeedbackItem> feedbackItems = new ArrayList<>();

                    if (snapshot.isEmpty()) {
                        txtWorkoutCount.setText("מספר אימונים שהושלמו: 0");
                        txtStatus.setText("עדיין אין משובים שמורים");
                        return;
                    }

                    java.util.HashSet<String> workoutIds =
                            new java.util.HashSet<>();

                    int feedbackCount = 0;

                    for (com.google.firebase.firestore.DocumentSnapshot doc
                            : snapshot.getDocuments()) {

                        feedbackCount++;

                        String workoutId = doc.getString("workoutId");

                        if (workoutId != null && !workoutId.isEmpty()) {
                            workoutIds.add(workoutId);
                        }

                        feedbackItems.add(new WorkoutFeedbackAdapter.FeedbackItem(
                                doc.getString("exercise"),
                                doc.getString("difficulty"),
                                Boolean.TRUE.equals(doc.getBoolean("pain")),
                                doc.getString("dateText")
                        ));
                    }

                    historyAdapter.submitItems(feedbackItems);

                    txtWorkoutCount.setText(
                            "מספר אימונים שהושלמו: " + workoutIds.size()
                    );

                    txtStatus.setText(
                            "נמצאו " + feedbackCount + " משובים"
                    );

                })
                .addOnFailureListener(e -> {
                    txtStatus.setText(
                            "טעינת ההיסטוריה נכשלה: " + e.getMessage()
                    );
                });
    }

}
