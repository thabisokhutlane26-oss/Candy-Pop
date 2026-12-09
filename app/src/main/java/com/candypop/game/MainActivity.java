package com.candypop.game;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final String PREFS_NAME = "CandyPopPrefs";
    private static final String SETTINGS_PREFS_NAME = "CandyPopSettings";
    private static final String KEY_HIGH_SCORE = "high_score";
    private static final String KEY_HIGHEST_LEVEL = "highest_level";
    private static final String KEY_COINS = "coins";
    private static final String KEY_SOUND_ENABLED = "sound_enabled";
    private static final String KEY_MUSIC_ENABLED = "music_enabled";
    private static final String KEY_VIBRATION_ENABLED = "vibration_enabled";
    private static final String KEY_DIFFICULTY = "difficulty";

    private TextView levelValueText;
    private TextView highScoreValueText;
    private TextView coinsValueText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildHomeUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshProgressStats();
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void buildHomeUi() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);

        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{
                        Color.parseColor("#FFEAF6"),
                        Color.parseColor("#F5F0FF"),
                        Color.parseColor("#E3F9F1")
                }
        );
        scrollView.setBackground(bg);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(24));

        // Top Header Row: Title + 100 LEVELS pill
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleBox.setLayoutParams(titleParams);

        TextView titleView = new TextView(this);
        titleView.setText("CANDY POP");
        titleView.setTextColor(Color.parseColor("#FF6EC7"));
        titleView.setTextSize(26f);
        titleView.setTypeface(null, Typeface.BOLD);

        TextView subtitleView = new TextView(this);
        subtitleView.setText("THE SWEET MATCH ADVENTURE");
        subtitleView.setTextColor(Color.parseColor("#6B5B85"));
        subtitleView.setTextSize(11f);
        subtitleView.setTypeface(null, Typeface.BOLD);

        titleBox.addView(titleView);
        titleBox.addView(subtitleView);

        TextView badgeView = new TextView(this);
        badgeView.setText("★ 100 LEVELS");
        badgeView.setTextColor(Color.parseColor("#5A2D82"));
        badgeView.setTextSize(12f);
        badgeView.setTypeface(null, Typeface.BOLD);
        badgeView.setPadding(dp(12), dp(7), dp(12), dp(7));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(Color.parseColor("#FFD93D"));
        badgeBg.setCornerRadius(dp(16));
        badgeView.setBackground(badgeBg);

        topBar.addView(titleBox);
        topBar.addView(badgeView);
        root.addView(topBar);

        // LET'S PLAY Banner Card
        LinearLayout banner = new LinearLayout(this);
        banner.setOrientation(LinearLayout.VERTICAL);
        banner.setGravity(Gravity.CENTER);
        banner.setPadding(dp(18), dp(20), dp(18), dp(20));
        LinearLayout.LayoutParams bannerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        bannerParams.topMargin = dp(18);
        banner.setLayoutParams(bannerParams);

        GradientDrawable bannerBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{
                        Color.parseColor("#FF6EC7"),
                        Color.parseColor("#9B5DE5"),
                        Color.parseColor("#A8E6CF")
                }
        );
        bannerBg.setCornerRadius(dp(20));
        banner.setBackground(bannerBg);

        TextView bannerTitle = new TextView(this);
        bannerTitle.setText("LET'S PLAY!");
        bannerTitle.setTextColor(Color.WHITE);
        bannerTitle.setTextSize(24f);
        bannerTitle.setTypeface(null, Typeface.BOLD);
        bannerTitle.setGravity(Gravity.CENTER);

        TextView bannerSub = new TextView(this);
        bannerSub.setText("Connect matching candies across 100 sweet levels.");
        bannerSub.setTextColor(Color.WHITE);
        bannerSub.setTextSize(13f);
        bannerSub.setGravity(Gravity.CENTER);
        bannerSub.setPadding(0, dp(4), 0, 0);

        banner.addView(bannerTitle);
        banner.addView(bannerSub);
        root.addView(banner);

        // Your Progress Card
        LinearLayout progressCard = new LinearLayout(this);
        progressCard.setOrientation(LinearLayout.VERTICAL);
        progressCard.setPadding(dp(16), dp(14), dp(16), dp(16));
        LinearLayout.LayoutParams progParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        progParams.topMargin = dp(16);
        progressCard.setLayoutParams(progParams);

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.WHITE);
        cardBg.setCornerRadius(dp(18));
        cardBg.setStroke(dp(2), Color.parseColor("#A8E6CF"));
        progressCard.setBackground(cardBg);

        TextView progHeading = new TextView(this);
        progHeading.setText("YOUR PROGRESS");
        progHeading.setTextColor(Color.parseColor("#7D6B99"));
        progHeading.setTextSize(11f);
        progHeading.setTypeface(null, Typeface.BOLD);
        progressCard.addView(progHeading);

        LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        statsRow.setPadding(0, dp(10), 0, 0);

        levelValueText = new TextView(this);
        highScoreValueText = new TextView(this);
        coinsValueText = new TextView(this);

        statsRow.addView(makeStatCell("LEVEL", levelValueText, Color.parseColor("#9B5DE5")));
        statsRow.addView(makeStatCell("HIGH SCORE", highScoreValueText, Color.parseColor("#FF6EC7")));
        statsRow.addView(makeStatCell("COINS", coinsValueText, Color.parseColor("#E09F00")));

        progressCard.addView(statsRow);
        root.addView(progressCard);

        // Big Green CONTINUE PLAYING Button
        Button continueBtn = makeMenuButton("▶  CONTINUE PLAYING", "#2ECC71", "#FFFFFF", 18f, dp(56));
        LinearLayout.LayoutParams contParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56)
        );
        contParams.topMargin = dp(18);
        continueBtn.setLayoutParams(contParams);
        continueBtn.setOnClickListener(v -> launchLevel(getHighestLevel()));
        root.addView(continueBtn);

        // 2x2 Grid: LEVELS, SCORES, SETTINGS, ABOUT
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams row1Params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        row1Params.topMargin = dp(14);
        row1.setLayoutParams(row1Params);

        Button levelsBtn = makeMenuButton("★ LEVELS", "#9B5DE5", "#FFFFFF", 15f, dp(52));
        Button scoresBtn = makeMenuButton("🏆 SCORES", "#FF6EC7", "#FFFFFF", 15f, dp(52));
        levelsBtn.setLayoutParams(halfRowParams(0, dp(6)));
        scoresBtn.setLayoutParams(halfRowParams(dp(6), 0));
        levelsBtn.setOnClickListener(v -> showLevelsDialog());
        scoresBtn.setOnClickListener(v -> showScoresDialog());
        row1.addView(levelsBtn);
        row1.addView(scoresBtn);
        root.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams row2Params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        row2Params.topMargin = dp(12);
        row2.setLayoutParams(row2Params);

        Button settingsBtn = makeMenuButton("⚙ SETTINGS", "#43AA8B", "#FFFFFF", 15f, dp(52));
        Button aboutBtn = makeMenuButton("ⓘ ABOUT", "#F9C74F", "#1F1B2E", 15f, dp(52));
        settingsBtn.setLayoutParams(halfRowParams(0, dp(6)));
        aboutBtn.setLayoutParams(halfRowParams(dp(6), 0));
        settingsBtn.setOnClickListener(v -> showSettingsDialog());
        aboutBtn.setOnClickListener(v -> showAboutDialog());
        row2.addView(settingsBtn);
        row2.addView(aboutBtn);
        root.addView(row2);

        // Footer
        TextView footer = new TextView(this);
        footer.setText("MADE FOR SWEET MOMENTS - CANDY POP");
        footer.setTextColor(Color.parseColor("#6B5B85"));
        footer.setTextSize(11f);
        footer.setTypeface(null, Typeface.BOLD);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        footerParams.topMargin = dp(24);
        footer.setLayoutParams(footerParams);
        root.addView(footer);

        scrollView.addView(root);
        setContentView(scrollView);
        refreshProgressStats();
    }

    private LinearLayout makeStatCell(String label, TextView valueView, int valueColor) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        valueView.setTextColor(valueColor);
        valueView.setTextSize(20f);
        valueView.setTypeface(null, Typeface.BOLD);
        valueView.setGravity(Gravity.CENTER);

        TextView labelView = new TextView(this);
        labelView.setText(label);
        labelView.setTextColor(Color.parseColor("#7D6B99"));
        labelView.setTextSize(10f);
        labelView.setTypeface(null, Typeface.BOLD);
        labelView.setGravity(Gravity.CENTER);

        cell.addView(valueView);
        cell.addView(labelView);
        return cell;
    }

    private LinearLayout.LayoutParams halfRowParams(int leftMargin, int rightMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(52), 1f);
        p.leftMargin = leftMargin;
        p.rightMargin = rightMargin;
        return p;
    }

    private Button makeMenuButton(String text, String bgHex, String textHex, float textSizeSp, int heightPx) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextColor(Color.parseColor(textHex));
        btn.setTextSize(textSizeSp);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setAllCaps(false);
        btn.setMinHeight(heightPx);

        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor(bgHex));
        d.setCornerRadius(dp(16));
        btn.setBackground(d);
        return btn;
    }

    private int getHighestLevel() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        return Math.max(1, Math.min(100, prefs.getInt(KEY_HIGHEST_LEVEL, 1)));
    }

    private void refreshProgressStats() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        int highest = getHighestLevel();
        int highScore = prefs.getInt(KEY_HIGH_SCORE, 0);
        int coins = prefs.getInt(KEY_COINS, 100);

        if (levelValueText != null) levelValueText.setText(String.valueOf(highest));
        if (highScoreValueText != null) highScoreValueText.setText(String.valueOf(highScore));
        if (coinsValueText != null) coinsValueText.setText(String.valueOf(coins));
    }

    private void launchLevel(int targetLevel) {
        Intent intent = new Intent(this, GameActivity.class);
        intent.putExtra("level", Math.max(1, Math.min(100, targetLevel)));
        startActivity(intent);
    }

    private void showLevelsDialog() {
        int highest = getHighestLevel();
        String[] labels = new String[100];
        for (int i = 0; i < 100; i++) {
            int lvl = i + 1;
            if (lvl < highest) {
                labels[i] = "Level " + lvl + "  ★★★";
            } else if (lvl == highest) {
                labels[i] = "Level " + lvl + "  (Current)";
            } else {
                labels[i] = "🔒 Level " + lvl;
            }
        }

        new AlertDialog.Builder(this)
                .setTitle("Choose Your Level (1 - 100)")
                .setItems(labels, (dialog, which) -> {
                    int chosen = which + 1;
                    if (chosen <= highest) {
                        launchLevel(chosen);
                    } else {
                        Toast.makeText(this, "Complete Level " + highest + " first to unlock Level " + chosen, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void showScoresDialog() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        int highScore = prefs.getInt(KEY_HIGH_SCORE, 0);
        int coins = prefs.getInt(KEY_COINS, 100);

        String message =
                "🥇 Gold Tier: 5,000+ pts\n"
                        + "🥈 Silver Tier: 2,000+ pts\n"
                        + "🥉 Bronze Tier: 500+ pts\n\n"
                        + "Your High Score: " + highScore + "\n"
                        + "Your Coins: " + coins;

        new AlertDialog.Builder(this)
                .setTitle("🏆 Scores & Ranks")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    private void showSettingsDialog() {
        SharedPreferences settings = getSharedPreferences(SETTINGS_PREFS_NAME, MODE_PRIVATE);
        boolean soundOn = settings.getBoolean(KEY_SOUND_ENABLED, true);
        boolean musicOn = settings.getBoolean(KEY_MUSIC_ENABLED, true);
        boolean vibOn = settings.getBoolean(KEY_VIBRATION_ENABLED, true);
        String diff = settings.getString(KEY_DIFFICULTY, "Easy");

        String[] items = {
                "Sound: " + (soundOn ? "ON" : "OFF"),
                "Music: " + (musicOn ? "ON" : "OFF"),
                "Vibration: " + (vibOn ? "ON" : "OFF"),
                "Difficulty: " + diff + " (Tap to cycle)",
                "Reset Progress"
        };

        new AlertDialog.Builder(this)
                .setTitle("⚙ Settings")
                .setItems(items, (dialog, which) -> {
                    SharedPreferences.Editor ed = settings.edit();
                    if (which == 0) {
                        ed.putBoolean(KEY_SOUND_ENABLED, !soundOn).apply();
                        showSettingsDialog();
                    } else if (which == 1) {
                        ed.putBoolean(KEY_MUSIC_ENABLED, !musicOn).apply();
                        showSettingsDialog();
                    } else if (which == 2) {
                        ed.putBoolean(KEY_VIBRATION_ENABLED, !vibOn).apply();
                        showSettingsDialog();
                    } else if (which == 3) {
                        String nextDiff = "Easy".equals(diff) ? "Medium" : ("Medium".equals(diff) ? "Hard" : "Easy");
                        ed.putString(KEY_DIFFICULTY, nextDiff).apply();
                        showSettingsDialog();
                    } else if (which == 4) {
                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                                .edit()
                                .putInt(KEY_HIGH_SCORE, 0)
                                .putInt(KEY_HIGHEST_LEVEL, 1)
                                .putInt(KEY_COINS, 100)
                                .apply();
                        refreshProgressStats();
                        Toast.makeText(this, "Progress reset", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Done", null)
                .show();
    }

    private void showAboutDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Candy Pop - The Sweet Match Adventure")
                .setMessage("Version 1.0\n\nMade for sweet moments with kids and adults.")
                .setPositiveButton("Share", (d, w) -> {
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("text/plain");
                    share.putExtra(Intent.EXTRA_TEXT, "Play Candy Pop - The Sweet Match Adventure (100 Levels)!");
                    startActivity(Intent.createChooser(share, "Share Candy Pop"));
                })
                .setNeutralButton("Rate Us", (d, w) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + getPackageName())));
                    } catch (Exception e) {
                        Toast.makeText(this, "Thanks for playing Candy Pop!", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }
}
