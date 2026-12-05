package com.voidpirates.zoro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Locale;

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

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        memory = getSharedPreferences("zoro_memory", MODE_PRIVATE);
        voiceEnabled = memory.getBoolean("voice_enabled", true);
        speech = new TextToSpeech(this, this);
        buildUi();
        restoreHistory();
        addMessage("ZORO", "Captain. ZORO command center is ready. Mission 06 build is installed.", false);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(18,16,18,14);
        root.setBackgroundColor(dark);

        TextView title = new TextView(this);
        title.setText("⚔  PROJECT ZORO");
        title.setTextColor(green);
        title.setTextSize(25);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0,12,0,4);
        title.setTypeface(null,1);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("ULTIMATE COMMAND CENTER  •  MISSION 06");
        sub.setTextColor(Color.LTGRAY);
        sub.setTextSize(10);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub);

        LinearLayout controls = new LinearLayout(this);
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
        controls.addView(voice, new LinearLayout.LayoutParams(0,48,1));
        controls.addView(clear, new LinearLayout.LayoutParams(0,48,1));
        root.addView(controls);

        ScrollView scroll = new ScrollView(this);
        messages = new LinearLayout(this);
        messages.setOrientation(LinearLayout.VERTICAL);
        messages.setPadding(8,12,8,12);
        scroll.addView(messages);
        root.addView(scroll, new LinearLayout.LayoutParams(-1,0,1));

        prompt = new EditText(this);
        prompt.setHint("Give ZORO a mission...");
        prompt.setTextColor(Color.WHITE);
        prompt.setHintTextColor(Color.GRAY);
        prompt.setBackgroundColor(Color.rgb(15,31,23));
        root.addView(prompt, new LinearLayout.LayoutParams(-1,-2));

        LinearLayout actions = new LinearLayout(this);
        Button mic = makeButton("🎙 SPEAK");
        mic.setOnClickListener(v -> startVoice());
        Button send = makeButton("SEND  ➤");
        send.setOnClickListener(v -> sendMessage());
        actions.addView(mic, new LinearLayout.LayoutParams(0,50,1));
        actions.addView(send, new LinearLayout.LayoutParams(0,50,1));
        root.addView(actions);
        setContentView(root);
    }

    private Button makeButton(String label) {
        Button b = new Button(this);
        b.setText(label); b.setTextColor(dark); b.setTextSize(12);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(green));
        return b;
    }

    private void addMessage(String who, String body, boolean fromUser) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(12,10,12,10);
        card.setBackgroundColor(fromUser ? Color.rgb(24,48,36) : Color.rgb(10,23,16));
        TextView heading = new TextView(this);
        heading.setText(who); heading.setTextColor(green); heading.setTextSize(10);
        heading.setTypeface(null,1);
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
        String answer = "I hear you, Captain. My AI engines are being connected. For now, I can capture your mission and keep it in local memory.";
        addMessage("ZORO", answer, false);
        saveExchange(user, answer);
        if (voiceEnabled && speechReady) speech.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "zoro_reply");
    }

    private void saveExchange(String user, String answer) {
        JSONArray history;
        try { history = new JSONArray(memory.getString("history", "[]")); }
        catch (Exception e) { history = new JSONArray(); }
        try { history.put(new JSONObject().put("user",user).put("assistant",answer).put("time",System.currentTimeMillis())); }
        catch (org.json.JSONException e) { return; }
        while (history.length() > 100) history.remove(0);
        memory.edit().putString("history",history.toString()).apply();
    }

    private void restoreHistory() {
        try {
            JSONArray history = new JSONArray(memory.getString("history","[]"));
            int start = Math.max(0, history.length()-5);
            for (int i=start; i<history.length(); i++) {
                JSONObject item = history.getJSONObject(i);
                addMessage("YOU • SAVED", item.optString("user"), true);
                addMessage("ZORO • MEMORY", item.optString("assistant"), false);
            }
        } catch (Exception ignored) { }
    }

    private void startVoice() {
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ta-IN");
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to ZORO / ZORO-விடம் பேசுங்கள்");
            startActivityForResult(intent, VOICE_REQUEST);
        } catch (Exception e) {
            addMessage("SYSTEM", "Speech recognition service is unavailable.", false);
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request,result,data);
        if (request == VOICE_REQUEST && result == RESULT_OK && data != null) {
            java.util.ArrayList<String> words = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (words != null && !words.isEmpty()) { prompt.setText(words.get(0)); sendMessage(); }
        }
    }

    @Override public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            speechReady = true;
            speech.setLanguage(new Locale("ta","IN"));
        }
    }

    @Override protected void onDestroy() {
        if (speech != null) speech.shutdown();
        super.onDestroy();
    }
}
