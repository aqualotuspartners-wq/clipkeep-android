package com.aqualotus.clipkeep;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import com.google.android.gms.ads.*;
import com.google.android.gms.ads.rewarded.*;
import com.google.android.ump.*;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public class MainActivity extends Activity {
    private static final int INK = 0xff29143d, PANEL = 0xfffae9f5, ACCENT = 0xffa52882;
    private static final int WHITE = 0xffffffff, MUTED = 0xff694b70;
    private static final long MAX_BYTES = 200L * 1024 * 1024;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private EditText input;
    private TextView status;
    private Button check, save, privacy, rewardButton, recent;
    private RewardedAd rewarded;
    private boolean loadingReward, loopPreview;
    private LinearLayout bannerSlot;
    private VideoView preview;
    private Uri clip;
    private AdView banner;
    private ScrollView screen;
    private LinearLayout resultCard;
    private String bannerUnit;
    private ConsentInformation consent;
    private boolean adsStarted, adsReady, busy, previewReady;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        screen = scroll;
        scroll.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xfff8edff, 0xfffff7fb, 0xfffff0e3}));
        scroll.setFillViewport(true);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            if (android.os.Build.VERSION.SDK_INT < 30) {
                view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
                return insets;
            }
            android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars()
                | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(28), dp(24), dp(32));
        scroll.addView(body);
        setContentView(scroll);

        TextView brand = label("↓  ClipKeep", 23, INK, true);
        brand.setLetterSpacing(-0.045f);
        add(body, brand, 40);
        TextView icon = label("↓", 29, WHITE, true);
        icon.setGravity(android.view.Gravity.CENTER);
        icon.setBackground(accentBackground(18));
        LinearLayout.LayoutParams iconFrame = new LinearLayout.LayoutParams(dp(56), dp(56));
        iconFrame.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        iconFrame.bottomMargin = dp(20);
        body.addView(icon, iconFrame);
        add(body, headline("Download Instagram", 34, INK), 0);
        add(body, headline("Stories & Reels", 41, ACCENT), 13);
        TextView intro = label("Paste an Instagram link to get started.", 16, MUTED, false);
        intro.setGravity(android.view.Gravity.CENTER);
        add(body, intro, 25);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(17), dp(16), dp(17));
        card.setBackground(background(WHITE, 24));
        card.setElevation(dp(4));
        add(body, card, 16);
        add(card, label("Instagram link", 16, INK, true), 8);
        input = new EditText(this);
        input.setSingleLine(true);
        input.setTextColor(INK);
        input.setHintTextColor(MUTED);
        input.setHint("https://www.instagram.com/…");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setPadding(dp(12), dp(12), dp(12), dp(12));
        input.setBackground(background(0xfffbf3fc, 12));
        LinearLayout linkRow = new LinearLayout(this);
        linkRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        linkRow.setBackground(background(0xfffbf3fc, 15));
        linkRow.setPadding(dp(4), dp(4), dp(4), dp(4));
        input.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        linkRow.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        linkRow.addView(button("Paste", false, v -> paste()), new LinearLayout.LayoutParams(-2, -2));
        add(card, linkRow, 12);
        check = button("Find video", true, v -> resolve());
        add(card, check, 0);
        recent = button("Use last link", false, v -> {
            input.setText(getPreferences(MODE_PRIVATE).getString("lastLink", ""));
            input.setSelection(input.length());
            status.setText("Link restored. Tap Find video to look it up.");
        });
        recent.setVisibility(getPreferences(MODE_PRIVATE).contains("lastLink") ? View.VISIBLE : View.GONE);
        add(body, recent, 8);
        add(body, button("How to copy an Instagram link", false, v ->
            new android.app.AlertDialog.Builder(this)
                .setTitle("Copy an Instagram link")
                .setMessage("Open a public Reel or active Story in Instagram. Tap Share, then Copy link. Return to ClipKeep and tap Paste link.")
                .setPositiveButton("Got it", null).show()), 12);
        if (BuildConfig.DEBUG) {
            add(body, button("Choose a video from this device", false, v -> pick()), 14);
        }
        status = label("", 15, MUTED, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(body, status, 12);
        resultCard = new LinearLayout(this);
        resultCard.setOrientation(LinearLayout.VERTICAL);
        resultCard.setPadding(dp(14), dp(14), dp(14), dp(14));
        resultCard.setBackground(background(WHITE, 24));
        resultCard.setVisibility(View.GONE);
        add(body, resultCard, 18);
        add(resultCard, label("Video preview", 18, INK, true), 10);
        preview = new VideoView(this);
        preview.setVisibility(View.GONE);
        LinearLayout.LayoutParams player = new LinearLayout.LayoutParams(-1, dp(235));
        player.bottomMargin = dp(12);
        resultCard.addView(preview, player);
        preview.setOnClickListener(v -> {
            if (preview.isPlaying()) preview.pause();
            else preview.start();
        });
        preview.setOnErrorListener((mp, what, extra) -> {
            status.setText("Preview unavailable. Choose another video.");
            select(null);
            return true;
        });
        save = button("Save to device", true, v -> save());
        add(resultCard, save, 8);
        rewardButton = button("Watch an ad to loop this preview", false, v -> showReward());
        add(resultCard, rewardButton, 0);
        preview.setOnCompletionListener(mediaPlayer -> {
            if (loopPreview && previewReady) preview.start();
        });
        add(body, button("Privacy policy", false, v ->
            startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://clipkeep-privacy.ghjjjje.chatgpt.site/")))), 10);
        bannerSlot = new LinearLayout(this);
        bannerSlot.setGravity(android.view.Gravity.CENTER);
        bannerSlot.setVisibility(View.GONE);
        bannerSlot.setPadding(0, dp(24), 0, dp(24));
        add(body, bannerSlot, 14);
        privacy = button("Privacy options", false, v ->
            UserMessagingPlatform.showPrivacyOptionsForm(this, error -> {
                clearBanner();
                rewarded = null;
                updatePrivacyOptions();
                if (consent.canRequestAds()) startAds();
                render();
            }));
        add(body, privacy, 0);
        privacy.setVisibility(View.GONE);
        render();
        requestConsent();
    }

    private void requestConsent() {
        consent = UserMessagingPlatform.getConsentInformation(this);
        ConsentRequestParameters.Builder params = new ConsentRequestParameters.Builder();
        if (BuildConfig.DEBUG) {
            params.setConsentDebugSettings(new ConsentDebugSettings.Builder(this)
                .setDebugGeography(ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_EEA)
                .build());
        }
        consent.requestConsentInfoUpdate(this, params.build(),
            () -> UserMessagingPlatform.loadAndShowConsentFormIfRequired(this, error -> onConsentReady()),
            error -> onConsentReady());
        // Consent stored from a previous session can request ads before this update returns.
        if (consent.canRequestAds()) startAds();
        updatePrivacyOptions();
    }

    private void onConsentReady() {
        if (isDestroyed()) return;
        updatePrivacyOptions();
        if (consent.canRequestAds()) startAds();
    }

    private void updatePrivacyOptions() {
        privacy.setVisibility(consent.getPrivacyOptionsRequirementStatus()
            == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED ? View.VISIBLE : View.GONE);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable background(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return view;
    }

    private TextView headline(String text, int size, int color) {
        TextView view = label(text, size, color, true);
        view.setGravity(android.view.Gravity.CENTER);
        view.setLetterSpacing(-0.055f);
        return view;
    }

    private GradientDrawable accentBackground(int radius) {
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0xff7431aa, 0xffa52882, 0xffbd265d});
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private Button button(String title, boolean primary, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(title);
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setTextColor(primary ? WHITE : INK);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(primary ? 0x32ffffff : 0x207431aa),
            primary ? accentBackground(15) : background(PANEL, 15), null));
        button.setMinHeight(dp(50));
        button.setOnClickListener(listener);
        return button;
    }

    private void add(LinearLayout parent, View view, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(margin);
        parent.addView(view, params);
    }

    private void paste() {
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        ClipData data = clipboard.getPrimaryClip();
        if (data != null && data.getItemCount() > 0)
            input.setText(data.getItemAt(0).coerceToText(this));
    }

    private void pick() {
        if (busy) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("video/mp4");
        startActivityForResult(intent, 1);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 1 && result == RESULT_OK && data != null && !busy) select(data.getData());
    }

    private void select(Uri video) {
        clip = video;
        previewReady = false;
        loopPreview = false;
        preview.stopPlayback();
        preview.setVisibility(video == null ? View.GONE : View.VISIBLE);
        if (video != null) {
            preview.setOnPreparedListener(mp -> {
                mp.setLooping(false);
                preview.seekTo(1);
                previewReady = true;
                render();
                screen.post(() -> screen.smoothScrollTo(0, resultCard.getTop()));

            });
            preview.setVideoURI(video);
            status.setText("Video ready · Tap preview to play or pause");
        }
        render();
    }

    private void resolve() {
        Uri link = Uri.parse(input.getText().toString().trim());
        String host = link.getHost();
        String path = link.getPath();
        if (!"https".equals(link.getScheme()) || link.getUserInfo() != null || link.getPort() != -1
            || !("instagram.com".equals(host) || "www.instagram.com".equals(host))
            || path == null || !path.matches("/(reel|p|tv)/[A-Za-z0-9_-]+/?|/stories/[A-Za-z0-9._]+/[0-9]+/?")) {
            status.setText("Enter a valid Instagram Reel, post or Story link.");
            return;
        }
        if (BuildConfig.RESOLVER_URL.trim().isEmpty()) {
            status.setText("Instagram lookup is unavailable in this build. You can choose a local video.");
            return;
        }
        select(null);
        busy = true;
        render();
        status.setText("Checking video availability…");
        worker.execute(() -> {
            Uri found = null;
            try {
                Uri endpoint = Uri.parse(BuildConfig.RESOLVER_URL);
                if (!"https".equals(endpoint.getScheme())) throw new IOException();
                HttpURLConnection connection = open(endpoint);
                try {
                    connection.setRequestMethod("POST");
                    connection.setReadTimeout(60000);
                    connection.setDoOutput(true);
                    connection.setRequestProperty("Content-Type", "application/json");
                    JSONObject payload = new JSONObject().put("url", "https://www.instagram.com" + path);
                    try (OutputStream output = connection.getOutputStream()) {
                        output.write(payload.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    }
                    try (InputStream response = connection.getInputStream()) {
                        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                        copy(response, bytes, 16384);
                        Uri candidate = Uri.parse(new JSONObject(bytes.toString("UTF-8")).getString("videoUrl"));
                        if ("https".equals(candidate.getScheme()) && endpoint.getHost().equals(candidate.getHost())
                            && endpoint.getPort() == candidate.getPort() && candidate.getUserInfo() == null) {
                            HttpURLConnection probe = open(candidate);
                            try {
                                probe.setRequestMethod("HEAD");
                                verifyVideo(probe);
                                found = candidate;
                            } finally { probe.disconnect(); }
                        }
                    }
                } finally { connection.disconnect(); }
            } catch (Exception ignored) { }
            Uri result = found;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                busy = false;
                if (result != null) {
                    getPreferences(MODE_PRIVATE).edit().putString("lastLink", "https://www.instagram.com" + path).apply();
                    recent.setVisibility(View.VISIBLE);
                }
                select(result);
                if (result == null) status.setText("This video is unavailable from the connected source.");
            });
        });
    }

    private static HttpURLConnection open(Uri uri) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(uri.toString()).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        connection.setInstanceFollowRedirects(false);
        return connection;
    }

    private static void verifyVideo(HttpURLConnection connection) throws IOException {
        String type = connection.getContentType();
        if (connection.getResponseCode() != 200 || type == null || !type.split(";")[0].equalsIgnoreCase("video/mp4")
            || connection.getContentLengthLong() > MAX_BYTES) throw new IOException();
    }

    private static void copy(InputStream input, OutputStream output, long limit) throws IOException {
        byte[] buffer = new byte[32768];
        long count = 0;
        for (int size; (size = input.read(buffer)) != -1;) {
            count += size;
            if (count > limit) throw new IOException();
            output.write(buffer, 0, size);
        }
        if (count == 0) throw new IOException();
    }

    private void save() {
        Uri selected = clip;
        if (selected == null || busy || !previewReady) return;
        busy = true;
        status.setText("Saving video…");
        render();
        worker.execute(() -> {
            Uri output = null;
            boolean saved = false;
            HttpURLConnection connection = null;
            try {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Video.Media.DISPLAY_NAME, "ClipKeep-" + System.currentTimeMillis() + ".mp4");
                values.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
                values.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/ClipKeep");
                values.put(MediaStore.Video.Media.IS_PENDING, 1);
                if ("https".equals(selected.getScheme())) {
                    connection = open(selected);
                    verifyVideo(connection);
                }
                try (InputStream source = connection == null
                        ? getContentResolver().openInputStream(selected) : connection.getInputStream()) {
                    if (source == null) throw new IOException();
                    output = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
                    if (output == null) throw new IOException();
                    try (OutputStream target = getContentResolver().openOutputStream(output)) {
                        if (target == null) throw new IOException();
                        copy(source, target, MAX_BYTES);
                    }
                }
                values.clear();
                values.put(MediaStore.Video.Media.IS_PENDING, 0);
                saved = getContentResolver().update(output, values, null, null) == 1;
            } catch (Exception ignored) {
            } finally {
                if (connection != null) connection.disconnect();
                if (!saved && output != null) {
                    try { getContentResolver().delete(output, null, null); } catch (Exception ignored) { }
                }
            }
            boolean result = saved;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                busy = false;
                render();
                status.setText(result ? "Saved in Movies / ClipKeep." : "Could not save. Try a valid MP4 under 200 MB.");
            });
        });
    }

    private void startAds() {
        if (adsStarted) return;
        adsStarted = true;
        MobileAds.initialize(this, result -> runOnUiThread(() -> {
            if (isDestroyed()) return;
            adsReady = true;
            render();
        }));
    }

    private void clearBanner() {
        if (banner == null) return;
        banner.destroy();
        bannerSlot.removeAllViews();
        bannerSlot.setVisibility(View.GONE);
        banner = null;
        bannerUnit = null;
    }

    private void updateBanner() {
        String unit = previewReady ? BuildConfig.BANNER_ID : BuildConfig.HOME_BANNER_ID;
        if (!adsReady || !consent.canRequestAds() || unit.isEmpty()) {
            clearBanner();
            return;
        }
        if (banner != null && unit.equals(bannerUnit)) return;
        clearBanner();
        AdView view = new AdView(this);
        banner = view;
        bannerUnit = unit;
        view.setAdSize(AdSize.BANNER);
        view.setAdUnitId(unit);
        view.setAdListener(new AdListener() {
            @Override public void onAdLoaded() {
                if (banner == view) bannerSlot.setVisibility(View.VISIBLE);
            }
        });
        bannerSlot.addView(view);
        view.loadAd(new AdRequest.Builder().build());
    }

    private void loadReward() {
        if (!previewReady || !adsReady || !consent.canRequestAds() ||
            rewarded != null || loadingReward || loopPreview) return;
        loadingReward = true;
        RewardedAd.load(this, BuildConfig.REWARDED_ID, new AdRequest.Builder().build(),
            new RewardedAdLoadCallback() {
                @Override public void onAdLoaded(RewardedAd ad) {
                    loadingReward = false;
                    if (isDestroyed() || !consent.canRequestAds()) return;
                    rewarded = ad;
                    updateRewardButton();
                }

                @Override public void onAdFailedToLoad(LoadAdError error) {
                    loadingReward = false;
                }
            });
    }

    private void updateRewardButton() {
        rewardButton.setVisibility(previewReady && rewarded != null && !loopPreview &&
            consent != null && consent.canRequestAds() ? View.VISIBLE : View.GONE);
        rewardButton.setEnabled(!busy);
    }

    private void showReward() {
        if (rewarded == null || !previewReady || busy || !consent.canRequestAds()) return;
        RewardedAd ad = rewarded;
        rewarded = null;
        updateRewardButton();
        preview.pause();
        ad.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override public void onAdDismissedFullScreenContent() {
                if (isDestroyed()) return;
                if (loopPreview && previewReady) preview.start();
                else loadReward();
            }

            @Override public void onAdFailedToShowFullScreenContent(AdError error) {
                if (isDestroyed()) return;
                status.setText("Ad unavailable. You can still save the video.");
                loadReward();
            }
        });
        ad.show(this, reward -> {
            if (isDestroyed()) return;
            loopPreview = true;
            preview.seekTo(0);
            status.setText("Looping preview unlocked.");
        });
    }

    private void render() {
        check.setEnabled(!busy);
        resultCard.setVisibility(previewReady || clip != null ? View.VISIBLE : View.GONE);
        check.setText(busy && !previewReady ? "Finding video…" : "Find video");
        save.setText(busy && previewReady ? "Saving…" : "Save to device");
        save.setVisibility(previewReady ? View.VISIBLE : View.GONE);
        save.setEnabled(!busy);
        updateBanner();
        updateRewardButton();
        loadReward();
    }

    @Override protected void onPause() {
        if (banner != null) banner.pause();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (banner != null) banner.resume();
    }

    @Override protected void onDestroy() {
        clearBanner();
        worker.shutdown();
        super.onDestroy();
    }
}
