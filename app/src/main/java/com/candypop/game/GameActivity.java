package com.candypop.game;

import android.app.Activity;
import android.content.SharedPreferences;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.view.Window;
import android.view.WindowManager;

public class GameActivity extends Activity {

    public static final String PREFS_NAME = "CandyPopPrefs";
    public static final String SETTINGS_PREFS_NAME = "CandyPopSettings";
    public static final String KEY_MUSIC_ENABLED = "music_enabled";
    public static final String KEY_HIGH_SCORE = "high_score";
    public static final String KEY_HIGHEST_LEVEL = "highest_level";

    private MediaPlayer musicPlayer;
    private SharedPreferences settings;
    private SharedPreferences gamePrefs;
    private GameView gameView;
    private int currentLevel = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN
        );

        settings = getSharedPreferences(SETTINGS_PREFS_NAME, MODE_PRIVATE);
        gamePrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        currentLevel = Math.max(1, getIntent().getIntExtra("level", 1));

        saveHighestLevelIfGreater(currentLevel);

        gameView = new GameView(this);
        gameView.setLevel(currentLevel);

        setContentView(gameView);
        updateMusic();
    }

    private void saveHighestLevelIfGreater(int level) {
        if (gamePrefs == null || level <= 0) {
            return;
        }
        int savedHighestLevel = gamePrefs.getInt(KEY_HIGHEST_LEVEL, 1);
        if (level > savedHighestLevel) {
            gamePrefs.edit().putInt(KEY_HIGHEST_LEVEL, level).apply();
        }
    }

    private void updateMusic() {
        boolean musicEnabled = settings.getBoolean(KEY_MUSIC_ENABLED, true);

        if (!musicEnabled) {
            if (musicPlayer != null && musicPlayer.isPlaying()) {
                musicPlayer.pause();
            }
            return;
        }

        if (musicPlayer == null) {
            musicPlayer = MediaPlayer.create(this, R.raw.candy_music);
            if (musicPlayer != null) {
                musicPlayer.setLooping(true);
                musicPlayer.setVolume(0.45f, 0.45f);
            }
        }

        if (musicPlayer != null && !musicPlayer.isPlaying()) {
            musicPlayer.start();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (settings != null) {
            updateMusic();
        }
    }

    @Override
    protected void onPause() {
        if (musicPlayer != null && musicPlayer.isPlaying()) {
            musicPlayer.pause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (gameView != null) {
            gameView.releaseAudio();
        }
        if (musicPlayer != null) {
            if (musicPlayer.isPlaying()) {
                musicPlayer.stop();
            }
            musicPlayer.release();
            musicPlayer = null;
        }
        super.onDestroy();
    }
}
