package com.candypop.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.ToneGenerator;

public class GameSound {

    public static final String PREFS_NAME = "CandyPopSettings";
    public static final String KEY_SOUND_ENABLED = "sound_enabled";
    public static final String KEY_MUSIC_ENABLED = "music_enabled";

    private ToneGenerator toneGenerator;
    private final SharedPreferences settings;

    public GameSound(Context context) {
        Context appContext = context.getApplicationContext();
        settings = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        try {
            toneGenerator = new ToneGenerator(AudioManager.STREAM_MUSIC, 80);
        } catch (RuntimeException ignored) {
            toneGenerator = null;
        }
    }

    public boolean isSoundEnabled() {
        return settings.getBoolean(KEY_SOUND_ENABLED, true);
    }

    public void setSoundEnabled(boolean enabled) {
        settings.edit().putBoolean(KEY_SOUND_ENABLED, enabled).apply();
    }

    public boolean isMusicEnabled() {
        return settings.getBoolean(KEY_MUSIC_ENABLED, true);
    }

    public void setMusicEnabled(boolean enabled) {
        settings.edit().putBoolean(KEY_MUSIC_ENABLED, enabled).apply();
    }

    private void triggerTone(int toneType, int durationMs) {
        if (!isSoundEnabled() || toneGenerator == null) {
            return;
        }
        try {
            toneGenerator.startTone(toneType, durationMs);
        } catch (RuntimeException ignored) {
            // Avoid audio errors interrupting gameplay
        }
    }

    public void playSelect() {
        triggerTone(ToneGenerator.TONE_PROP_BEEP, 35);
    }

    public void playPop() {
        triggerTone(ToneGenerator.TONE_PROP_BEEP2, 75);
    }

    public void playCombo() {
        triggerTone(ToneGenerator.TONE_PROP_ACK, 120);
    }

    public void playComplete() {
        triggerTone(ToneGenerator.TONE_PROP_PROMPT, 180);
    }

    public void release() {
        if (toneGenerator != null) {
            try {
                toneGenerator.release();
            } catch (RuntimeException ignored) {
                // Ignore if already released
            }
            toneGenerator = null;
        }
    }
}
