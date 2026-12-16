package ascendancy.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

/**
 * A real Android keyboard for the tests. The system binds it like any other keyboard and gives it the one connection of the focused field.
 * It writes like a phone keyboard does: the current word stays underlined and is replaced as a whole with every letter.
 * Java, because it runs in its own process, where the Kotlin library of the app does not exist.
 */
public class TestKeyboard extends InputMethodService {
    private static final String ACTION = "ascendancy.test.KEYBOARD";
    private final Handler hands = new Handler(Looper.getMainLooper());
    private int starts;
    private BroadcastReceiver commands;

    @Override public void onCreate() {
        super.onCreate();
        commands = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                String word = intent.getStringExtra("word");
                if (word == null) { setResultData(state()); return; }
                InputConnection field = getCurrentInputConnection();
                if (field == null) { setResultData(state()); return; }
                field.beginBatchEdit();
                field.finishComposingText();
                field.setSelection(0, seen(field).length());
                field.commitText("", 1);
                field.endBatchEdit();
                write(Uri.decode(word), 1, intent.getIntExtra("pause", 60), goAsync());
            }
        };
        registerReceiver(commands, new IntentFilter(ACTION), Context.RECEIVER_EXPORTED);
    }

    private void write(String word, int end, int pause, BroadcastReceiver.PendingResult done) {
        hands.postDelayed(() -> {
            InputConnection field = getCurrentInputConnection();
            if (field == null || end > word.length()) { done.setResultData(state()); done.finish(); return; }
            field.setComposingText(word.substring(0, end), 1);
            write(word, end + 1, pause, done);
        }, pause);
    }

    private static String seen(InputConnection field) {
        CharSequence before = field.getTextBeforeCursor(400, 0), marked = field.getSelectedText(0), after = field.getTextAfterCursor(400, 0);
        return (before == null ? "" : before.toString()) + (marked == null ? "" : marked) + (after == null ? "" : after);
    }

    /** Number of fields opened so far, then what the keyboard sees. */
    private String state() {
        InputConnection field = getCurrentInputConnection();
        return starts + "|" + (field == null ? "-" : "+" + Uri.encode(seen(field)));
    }

    @Override public void onStartInput(EditorInfo attribute, boolean restarting) {
        super.onStartInput(attribute, restarting);
        if (attribute != null && attribute.inputType != 0) starts++;
    }

    @Override public boolean onEvaluateFullscreenMode() { return false; }

    @Override public void onDestroy() {
        unregisterReceiver(commands);
        super.onDestroy();
    }
}
