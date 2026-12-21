package com.limelight.paladin.android;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.limelight.paladin.core.InputSink;

/**
 * A one-line text box pinned to the top of the screen with the phone keyboard. Send types the
 * message into the game's chat: Enter (opens the chat box), the text, Enter (sends it).
 * Nothing reaches the PC until Send is tapped, so the game keeps running while you type.
 */
final class ChatBar {
    /** Gap so the game has opened its chat box before the text arrives. */
    private static final long STEP_MS = 120;

    private final Activity activity;
    private final FrameLayout root;
    private final InputSink sink;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout bar;
    private EditText input;

    ChatBar(Activity activity, FrameLayout root, InputSink sink) {
        this.activity = activity;
        this.root = root;
        this.sink = sink;
    }

    boolean isShowing() { return bar != null; }

    void show() {
        if (bar != null) { focus(); return; }
        int pad = dp(6);
        bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(pad, pad, pad, pad);
        bar.setBackgroundColor(0xE0101014);
        bar.setClickable(true); // touches on the bar never fall through to the game

        input = new EditText(activity);
        input.setSingleLine(true);
        input.setHint("Message (Send types it into chat)");
        input.setHintTextColor(0xFF9A9A9A);
        input.setTextColor(Color.WHITE);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF24242A);
        bg.setCornerRadius(dp(8));
        bg.setStroke(dp(1), 0xFF5A5A66);
        input.setBackground(bg);
        input.setPadding(dp(10), dp(8), dp(10), dp(8));
        input.setOnEditorActionListener((v, actionId, ev) -> {
            boolean enter = ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER && ev.getAction() == KeyEvent.ACTION_DOWN;
            if (actionId == EditorInfo.IME_ACTION_SEND || enter) { send(); return true; }
            return false;
        });
        bar.addView(input, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button sendBtn = new Button(activity);
        sendBtn.setText("Send");
        sendBtn.setOnClickListener(v -> send());
        bar.addView(sendBtn, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        Button close = new Button(activity);
        close.setText("\u2715");
        close.setOnClickListener(v -> dismiss());
        bar.addView(close, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        root.addView(bar, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        bar.bringToFront();
        focus();
    }

    private void focus() {
        input.requestFocus();
        // Ask after the view is attached, or the keyboard may refuse to open.
        input.postDelayed(() -> {
            InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && input != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
        }, 80);
    }

    private void send() {
        if (input == null) return;
        final String text = input.getText().toString().trim();
        dismiss();
        if (text.isEmpty()) return;
        tap(KeyEvent.KEYCODE_ENTER);                         // open the game's chat box
        handler.postDelayed(() -> sink.text(text), STEP_MS); // type the message
        // Text goes out in 512-byte chunks 15 ms apart; leave room before the final Enter.
        long chunks = 1 + text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length / 512;
        handler.postDelayed(() -> tap(KeyEvent.KEYCODE_ENTER), STEP_MS * 2 + chunks * 20);
    }

    private void tap(int code) {
        sink.key(code, true);
        sink.key(code, false);
    }

    void dismiss() {
        if (bar == null) return;
        InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        input.clearFocus();
        root.removeView(bar);
        bar = null;
        input = null;
        // Give focus back to the stream so a hardware keyboard keeps working.
        View focus = activity.getCurrentFocus();
        if (focus == null && root.getChildCount() > 0) root.getChildAt(0).requestFocus();
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, activity.getResources().getDisplayMetrics()));
    }
}
