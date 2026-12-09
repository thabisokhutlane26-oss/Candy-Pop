package com.candypop.game;

import android.app.Activity;
import android.content.SharedPreferences;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.view.Window;
import android.view.WindowManager;

public class GameActivity extends Activity {

    public static final String PREFS_NAME = "CandyPopSettings";
    public static final String KEY_MUSIC_ENABLED = "music_enabled";
    public static final String KEY_HIGH_SCORE = "high_score";
    public static final String KEY_HIGHEST_LEVEL = "highest_level";

    private MediaPlayer musicPlayer;
    private SharedPreferences settings;
    private GameView gameView;
    private int currentLevel = 1;
    private int currentScore = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN
        );

        settings = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        currentLevel = Math.max(1, getIntent().getIntExtra("level", 1));

        saveHighestLevelIfGreater(currentLevel);

        gameView = new GameView(this);
        gameView.setLevel(currentLevel);
        gameView.setGameListener(new GameView.GameListener() {
            @Override
            public void onScoreChanged(int newScore) {
                currentScore = newScore;
                saveHighScoreIfGreater(currentScore);
            }

            @Override
            public void onLevelCompleted(int completedLevel, int finalScore) {
                currentScore = finalScore;
                saveHighScoreIfGreater(finalScore);
                saveHighestLevelIfGreater(completedLevel + 1);
            }
        });

        setContentView(gameView);
        updateMusic();
    }

    private void saveHighScoreIfGreater(int score) {
        if (settings == null || score <= 0) {
            return;
        }
        int savedHighScore = settings.getInt(KEY_HIGH_SCORE, 0);
        if (score > savedHighScore) {
            settings.edit().putInt(KEY_HIGH_SCORE, score).apply();
        }
    }

    private void saveHighestLevelIfGreater(int level) {
        if (settings == null || level <= 0) {
            return;
        }
        int savedHighestLevel = settings.getInt(KEY_HIGHEST_LEVEL, 1);
        if (level > savedHighestLevel) {
            settings.edit().putInt(KEY_HIGHEST_LEVEL, level).apply();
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
        saveHighScoreIfGreater(currentScore);
        if (musicPlayer != null && musicPlayer.isPlaying()) {
            musicPlayer.pause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        saveHighScoreIfGreater(currentScore);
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
