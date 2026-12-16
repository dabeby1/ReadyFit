package com.example.readyfit;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Client for the ReadyFit Cloudflare Worker. The Gemini secret stays server-side. */
public final class ReadyFitAiService {
    private static final String ENDPOINT = "https://readyfit-ai.eyalbm09.workers.dev";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private ReadyFitAiService() { }

    public interface AiCallback {
        void onSuccess(String result);
        void onFailure(String error);
    }

    public static void sendPrompt(String prompt, AiCallback callback) {
        if (prompt == null || prompt.trim().isEmpty()) {
            callback.onFailure("לא נשלח תוכן ליצירת התוכנית");
            return;
        }

        EXECUTOR.execute(() -> {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(ENDPOINT).openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(20000);
                connection.setReadTimeout(60000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");

                JSONObject request = new JSONObject();
                request.put("prompt", prompt);
                byte[] body = request.toString().getBytes(StandardCharsets.UTF_8);
                connection.setFixedLengthStreamingMode(body.length);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(body);
                }

                int status = connection.getResponseCode();
                InputStream stream = status >= 200 && status < 300
                        ? connection.getInputStream() : connection.getErrorStream();
                String responseText = readFully(stream);
                JSONObject response = new JSONObject(responseText);

                if (status < 200 || status >= 300) {
                    String details = response.optString("details", response.optString("error", ""));
                    throw new IllegalStateException("שרת ה-AI החזיר שגיאה (" + status + ")"
                            + (details.isEmpty() ? "" : ": " + details));
                }

                if (!response.optBoolean("success", false)) {
                    throw new IllegalStateException(response.optString("error", "השרת לא אישר את הבקשה"));
                }
                String answer = response.optString("answer", "").trim();
                if (answer.isEmpty()) throw new IllegalStateException("ה-AI החזיר תשובה ריקה");
                String finalAnswer = answer;
                MAIN.post(() -> callback.onSuccess(finalAnswer));
            } catch (Exception e) {
                String error = e.getMessage() == null ? "לא ניתן להתחבר לשרת ה-AI" : e.getMessage();
                MAIN.post(() -> callback.onFailure(error));
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private static String readFully(InputStream stream) throws Exception {
        if (stream == null) return "{}";
        StringBuilder result = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) result.append(line);
        }
        return result.toString();
    }
}
