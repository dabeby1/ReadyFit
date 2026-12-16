package com.example.readyfit;

import java.util.ArrayList;
import java.util.List;

/** A Firestore-friendly representation of one 30-day training plan. */
public class MonthlyWorkoutPlan {
    public String planId;
    public String startDate;
    public String targetUnit;
    public String summary;
    public String lastFeedbackId;
    public int generatorVersion;
    public List<DailyWorkout> workouts;

    public MonthlyWorkoutPlan() {
        workouts = new ArrayList<>();
    }

    public static class DailyWorkout {
        public String date;
        public String title;
        public String description;
        public String duration;
        public String difficulty;
        public String category;
        public boolean restDay;
        public List<String> exercises;

        public DailyWorkout() {
            exercises = new ArrayList<>();
        }

        public boolean isValid() {
            return date != null && !date.trim().isEmpty()
                    && title != null && !title.trim().isEmpty()
                    && description != null && duration != null
                    && difficulty != null && category != null
                    && exercises != null && !exercises.isEmpty();
        }

        public WorkoutData toWorkoutData() {
            return new WorkoutData(title, description, duration, difficulty,
                    category, exercises == null ? new ArrayList<>() : exercises);
        }
    }

    public boolean isValid() {
        if (planId == null || startDate == null || workouts == null || workouts.size() != 30) {
            return false;
        }
        for (DailyWorkout workout : workouts) {
            if (workout == null || !workout.isValid()) return false;
        }
        return true;
    }
}
