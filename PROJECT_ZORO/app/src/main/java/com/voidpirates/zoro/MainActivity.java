package com.voidpirates.zoro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity implements TextToSpeech.OnInitListener {
    private static final int VOICE_REQUEST = 41;
    private LinearLayout messages;
    private EditText prompt;
    private TextToSpeech speech;
    private boolean speechReady = false;
    private boolean voiceEnabled = true;
    private final int green = Color.rgb(56,232,135);
    private final int dark = Color.rgb(7,17,13);
    private android.content.SharedPreferences memory;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private String apiKey = ""; // Kept in memory only; never persisted.
    private TextView connectionStatus;
    private Button sendButton;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        memory = getSharedPreferences("zoro_memory", MODE_PRIVATE);
        voiceEnabled = memory.getBoolean("voice_enabled", true);
        speech = new TextToSpeech(this, this);
        buildUi();
        restoreHistory();
        addMessage("ZORO", "Captain. Mission 07 online connector is ready to configure. Set an HTTPS-compatible AI endpoint in AI SETTINGS.", false);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(18,16,18,14);
        root.setBackgroundColor(dark);
        TextView title = new TextView(this);
        title.setText("⚔  PROJECT ZORO"); title.setTextColor(green); title.setTextSize(25);
        title.setGravity(Gravity.CENTER); title.setPadding(0,12,0,4); title.setTypeface(null,1);
        root.addView(title);
        TextView sub = new TextView(this);
        sub.setText("ULTIMATE COMMAND CENTER  •  MISSION 07");
        sub.setTextColor(Color.LTGRAY); sub.setTextSize(10); sub.setGravity(Gravity.CENTER);
        root.addView(sub);

        LinearLayout controls = new LinearLayout(this);
        Button settings = makeButton("AI SETTINGS");
        settings.setOnClickListener(v -> showAiSettings());
        Button voice = makeButton(voiceEnabled ? "VOICE ON" : "VOICE OFF");
        voice.setOnClickListener(v -> {
            voiceEnabled = !voiceEnabled;
            memory.edit().putBoolean("voice_enabled", voiceEnabled).apply();
            voice.setText(voiceEnabled ? "VOICE ON" : "VOICE OFF");
        });
        Button clear = makeButton("CLEAR MEMORY");
        clear.setOnClickListener(v -> new AlertDialog.Builder(this)
            .setTitle("Clear ZORO memory?")
            .setMessage("Delete saved conversations from this phone?")
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("CLEAR", (d,w) -> {
                memory.edit().remove("history").apply();
                messages.removeAllViews();
                addMessage("MEMORY CORE", "Local conversation history cleared.", false);
            }).show());
        controls.addView(settings, new LinearLayout.LayoutParams(0,48,1));
        controls.addView(voice, new LinearLayout.LayoutParams(0,48,1));
        controls.addView(clear, new LinearLayout.LayoutParams(0,48,1));
        root.addView(controls);

        connectionStatus = new TextView(this);
        updateConnectionStatus();
        connectionStatus.setTextColor(Color.LTGRAY);
        connectionStatus.setTextSize(11);
        connectionStatus.setPadding(4,6,4,6);
        root.addView(connectionStatus);

        ScrollView scroll = new ScrollView(this);
        messages = new LinearLayout(this);
        messages.setOrientation(LinearLayout.VERTICAL);
        messages.setPadding(8,12,8,12);
        scroll.addView(messages);
        root.addView(scroll, new LinearLayout.LayoutParams(-1,0,1));

        prompt = new EditText(this);
        prompt.setHint("Give ZORO a mission...");
        prompt.setTextColor(Color.WHITE); prompt.setHintTextColor(Color.GRAY);
        prompt.setBackgroundColor(Color.rgb(15,31,23));
        root.addView(prompt, new LinearLayout.LayoutParams(-1,-2));

        LinearLayout actions = new LinearLayout(this);
        Button mic = makeButton("🎙 SPEAK");
        mic.setOnClickListener(v -> startVoice());
        sendButton = makeButton("SEND  ➤");
        sendButton.setOnClickListener(v -> sendMessage());
        actions.addView(mic, new LinearLayout.LayoutParams(0,50,1));
        actions.addView(sendButton, new LinearLayout.LayoutParams(0,50,1));
        root.addView(actions);
        setContentView(root);
    }

    private Button makeButton(String label) {
        Button b = new Button(this);
        b.setText(label); b.setTextColor(dark); b.setTextSize(11);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(green));
        return b;
    }

    private void updateConnectionStatus() {
        String endpoint = memory.getString("endpoint", "");
        String model = memory.getString("model", "");
        if (connectionStatus != null) {
            connectionStatus.setText(endpoint.isEmpty()
                ? "AI ENGINE: NOT CONFIGURED  •  Open AI SETTINGS"
                : "AI ENGINE: ENDPOINT SAVED  •  " + model + (apiKey.isEmpty() ? "  •  KEY NOT SET" : "  •  KEY IN SESSION"));
        }
    }

    private void showAiSettings() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(24,8,24,4);
        EditText endpoint = new EditText(this);
        endpoint.setSingleLine(true);
        endpoint.setHint("https://your-provider.example/v1");
        endpoint.setText(memory.getString("endpoint", ""));
        EditText model = new EditText(this);
        model.setSingleLine(true);
        model.setHint("Model name");
        model.setText(memory.getString("model", ""));
        EditText key = new EditText(this);
        key.setSingleLine(true);
        key.setHint("API key (optional; session only)");
        key.setInputType(129);
        panel.addView(new TextView(this) {{ setText("OpenAI-compatible HTTPS endpoint"); setTextColor(Color.WHITE); }});
        panel.addView(endpoint);
        panel.addView(new TextView(this) {{ setText("Model"); setTextColor(Color.WHITE); }});
        panel.addView(model);
        panel.addView(new TextView(this) {{ setText("API key — not saved to disk"); setTextColor(Color.WHITE); }});
        panel.addView(key);
        new AlertDialog.Builder(this).setTitle("ZORO AI ENGINE")
            .setMessage("Enter a provider base URL ending in /v1 (or a full /chat/completions URL). HTTPS only. Your key stays in app memory until the app closes.")
            .setView(panel)
            .setNegativeButton("CANCEL", null)
            .setNeutralButton("DISCONNECT", (d,w) -> {
                memory.edit().remove("endpoint").remove("model").apply();
                apiKey = "";
                updateConnectionStatus();
                addMessage("SYSTEM", "AI endpoint disconnected.", false);
            })
            .setPositiveButton("SAVE", (d,w) -> {
                String url = endpoint.getText().toString().trim();
                String name = model.getText().toString().trim();
                String secret = key.getText().toString().trim();
                if (!url.isEmpty() && !url.startsWith("https://")) {
                    addMessage("SYSTEM", "For safety, this connector accepts HTTPS endpoints only.", false);
                    return;
                }
                if (!url.isEmpty() && name.isEmpty()) {
                    addMessage("SYSTEM", "Enter a model name as well as the endpoint.", false);
                    return;
                }
                memory.edit().putString("endpoint",url).putString("model",name).apply();
                apiKey = secret;
                updateConnectionStatus();
                addMessage("SYSTEM", url.isEmpty() ? "AI endpoint cleared." : "AI endpoint saved. API key is kept only for this app session.", false);
            }).show();
    }

    private void addMessage(String who, String body, boolean fromUser) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL); card.setPadding(12,10,12,10);
        card.setBackgroundColor(fromUser ? Color.rgb(24,48,36) : Color.rgb(10,23,16));
        TextView heading = new TextView(this);
        heading.setText(who); heading.setTextColor(green); heading.setTextSize(10); heading.setTypeface(null,1);
        TextView text = new TextView(this);
        text.setText(body); text.setTextColor(Color.WHITE); text.setTextSize(15);
        card.addView(heading); card.addView(text);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin = 10;
        messages.addView(card, lp);
    }

    private void sendMessage() {
        String user = prompt.getText().toString().trim();
        if (user.isEmpty()) return;
        prompt.setText("");
        addMessage("YOU", user, true);
        String endpoint = memory.getString("endpoint", "");
        String model = memory.getString("model", "");
        if (endpoint.isEmpty()) {
            String answer = "Captain, no AI endpoint is configured yet. Open AI SETTINGS and add an HTTPS-compatible provider. No fake AI answer has been generated.";
            addMessage("ZORO", answer, false);
            saveExchange(user, answer);
            speak(answer);
            return;
        }
        sendButton.setEnabled(false);
        addMessage("ZORO", "Connecting to your configured AI engine…", false);
        network.execute(() -> {
            String answer;
            try { answer = requestChat(endpoint, model, user); }
            catch (Exception e) { answer = "Connection failed: " + safeError(e.getMessage()); }
            final String reply = answer;
            main.post(() -> {
                sendButton.setEnabled(true);
                addMessage("ZORO", reply, false);
                saveExchange(user, reply);
                speak(reply);
            });
        });
    }

    private String requestChat(String base, String model, String user) throws Exception {
        String target = base.endsWith("/") ? base.substring(0,base.length()-1) : base;
        if (!target.endsWith("/chat/completions")) target += "/chat/completions";
        HttpURLConnection c = (HttpURLConnection)new URL(target).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(15000); c.setReadTimeout(45000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type","application/json; charset=utf-8");
        c.setRequestProperty("Accept","application/json");
        if (!apiKey.isEmpty()) c.setRequestProperty("Authorization","Bearer "+apiKey);
        JSONObject body = new JSONObject();
        body.put("model",model);
        JSONArray msgs = new JSONArray();
        msgs.put(new JSONObject().put("role","system").put("content","You are ZORO, a helpful, honest, concise personal AI assistant. Address the user as Captain. Never claim tools or actions you did not perform."));
        msgs.put(new JSONObject().put("role","user").put("content",user));
        body.put("messages",msgs); body.put("temperature",0.7);
        try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
        int status = c.getResponseCode();
        InputStream stream = status >= 200 && status < 300 ? c.getInputStream() : c.getErrorStream();
        StringBuilder result = new StringBuilder();
        if (stream != null) try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))) {
            String line; while ((line=reader.readLine())!=null) result.append(line);
        }
        c.disconnect();
        JSONObject json = new JSONObject(result.toString());
        if (status < 200 || status >= 300) throw new IOException("HTTP "+status+": "+json.optString("error",result.toString()));
        JSONArray choices = json.optJSONArray("choices");
        if (choices == null || choices.length()==0) throw new IOException("Provider returned no chat choices.");
        JSONObject message = choices.getJSONObject(0).optJSONObject("message");
        String content = message == null ? "" : message.optString("content","");
        if (content.trim().isEmpty()) throw new IOException("Provider returned an empty response.");
        return content.trim();
    }

    private String safeError(String error) {
        if (error == null || error.isEmpty()) return "Please check internet access, endpoint, model and provider settings.";
        return error.length()>240 ? error.substring(0,240) : error;
    }

    private void speak(String answer) {
        if (voiceEnabled && speechReady) speech.speak(answer,TextToSpeech.QUEUE_FLUSH,null,"zoro_reply");
    }

    private void saveExchange(String user, String answer) {
        JSONArray history;
        try { history = new JSONArray(memory.getString("history","[]")); }
        catch (Exception e) { history = new JSONArray(); }
        try { history.put(new JSONObject().put("user",user).put("assistant",answer).put("time",System.currentTimeMillis())); }
        catch (org.json.JSONException e) { return; }
        while (history.length()>100) history.remove(0);
        memory.edit().putString("history",history.toString()).apply();
    }

    private void restoreHistory() {
        try {
            JSONArray history = new JSONArray(memory.getString("history","[]"));
            int start = Math.max(0,history.length()-5);
            for (int i=start;i<history.length();i++) {
                JSONObject item = history.getJSONObject(i);
                addMessage("YOU • SAVED",item.optString("user"),true);
                addMessage("ZORO • MEMORY",item.optString("assistant"),false);
            }
        } catch (Exception ignored) { }
    }

    private void startVoice() {
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"ta-IN");
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT,"Speak to ZORO / ZORO-விடம் பேசுங்கள்");
            startActivityForResult(intent,VOICE_REQUEST);
        } catch (Exception e) { addMessage("SYSTEM","Speech recognition service is unavailable.",false); }
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request==VOICE_REQUEST && result==RESULT_OK && data!=null) {
            java.util.ArrayList<String> words=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (words!=null && !words.isEmpty()) { prompt.setText(words.get(0)); sendMessage(); }
        }
    }

    @Override public void onInit(int status) {
        if (status==TextToSpeech.SUCCESS) { speechReady=true; speech.setLanguage(new Locale("ta","IN")); }
    }

    @Override protected void onDestroy() {
        network.shutdownNow();
        if (speech!=null) speech.shutdown();
        super.onDestroy();
    }
}
