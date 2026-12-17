package com.iptv.player;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PlayerActivity extends AppCompatActivity {

    private ExoPlayer player;
    private int retryCount = 0;
    private int failedSources = 0;
    private LinearLayout topBar;
    private LinearLayout bottomBar;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideBar = () -> {
        topBar.animate().alpha(0f).setDuration(400).start();
        if (bottomBar != null) bottomBar.animate().alpha(0f).setDuration(400).start();
    };
    private final Runnable refreshPrograms = new Runnable() {
        @Override public void run() {
            updateNowNext();
            handler.postDelayed(this, 30000);
        }
    };

    /** 该频道的全部源。只有一个时「换源」按钮置灰。 */
    private final List<Source> sources = new ArrayList<>();
    private int sourceIndex = 0;
    private TextView sourceBtn;
    private TextView sourceLabel;
    private String channelId;
    private List<Program> epgPrograms = new ArrayList<>();
    private boolean isFullscreen = false;
    private int normalOrientation;
    private boolean resumeOnResume = false;

    private final androidx.media3.common.Player.Listener playerListener =
            new androidx.media3.common.Player.Listener() {
                @Override
                public void onIsPlayingChanged(boolean playing) {
                    if (playing) {
                        retryCount = 0;
                        failedSources = 0;
                    }
                }

                @Override
                public void onPlayerError(PlaybackException e) {
                    if (sources.isEmpty()) return;
                    if (retryCount < 2) {
                        retryCount++;
                        handler.postDelayed(() -> {
                            if (player != null) playCurrent();
                        }, 1500);
                    } else if (failedSources + 1 < sources.size()) {
                        // 当前源重试两次仍失败 -> 自动换下一个源
                        failedSources++;
                        sourceIndex = (sourceIndex + 1) % sources.size();
                        retryCount = 0;
                        updateSourceUi();
                        Toast.makeText(PlayerActivity.this,
                                "线路失败，已换到源 " + (sourceIndex + 1) + "/" + sources.size(),
                                Toast.LENGTH_SHORT).show();
                        handler.postDelayed(() -> {
                            if (player != null) playCurrent();
                        }, 800);
                    } else {
                        Toast.makeText(PlayerActivity.this,
                                sources.size() > 1 ? "该频道所有源都播放失败" : "该频道暂时无法播放，请换个频道试试",
                                Toast.LENGTH_SHORT).show();
                    }
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);

        String name = getIntent().getStringExtra("name");
        channelId = getIntent().getStringExtra("id");
        ((TextView) findViewById(R.id.playerTitle)).setText(name);

        java.io.Serializable srcExtra = getIntent().getSerializableExtra("sources");
        if (srcExtra instanceof List) {
            for (Object o : (List<?>) srcExtra) {
                if (o instanceof Source) sources.add((Source) o);
            }
        }
        if (sources.isEmpty()) {
            ArrayList<String> urls = getIntent().getStringArrayListExtra("urls");
            if (urls != null) {
                for (String u : urls) if (u != null && !u.isEmpty()) sources.add(new Source(u));
            }
        }
        if (sources.isEmpty()) {
            String single = getIntent().getStringExtra("url");
            if (single != null && !single.isEmpty()) sources.add(new Source(single));
        }
        sourceIndex = 0;

        topBar = findViewById(R.id.playerTopBar);
        bottomBar = findViewById(R.id.playerBottomBar);
        sourceLabel = findViewById(R.id.playerSource);
        sourceBtn = findViewById(R.id.sourceBtn);
        updateSourceUi();

        normalOrientation = getResources().getConfiguration().orientation;
        TextView fullBtn = findViewById(R.id.fullscreenBtn);
        isFullscreen = normalOrientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        fullBtn.setText(isFullscreen ? "退出全屏" : "全屏");
        fullBtn.setOnClickListener(v -> toggleFullscreen());
        sourceBtn.setOnClickListener(v -> switchSource());

        epgPrograms = EpgParser.parse(Loader.readCacheString(this, "epg.xml"));
        updateNowNext();
        handler.postDelayed(refreshPrograms, 30000);

        PlayerView pv = findViewById(R.id.playerView);
        // 关掉 Media3 自带的控制条，否则会和自绘的顶栏/信息条抢画面
        pv.setUseController(false);
        // 拦截触摸：重现标题栏后再自动隐藏
        pv.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) showBarTemporarily();
            return false;
        });

        playCurrent();
        // 播放开始 5 秒后自动淡出标题栏
        handler.postDelayed(hideBar, 5000);
    }

    private void playCurrent() {
        if (sources.isEmpty()) return;
        Source src = sources.get(sourceIndex);
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(10000)
                .setReadTimeoutMs(15000);
        if (!src.userAgent.isEmpty()) http.setUserAgent(src.userAgent);
        if (!src.referrer.isEmpty()) {
            Map<String, String> headers = new HashMap<>();
            headers.put("Referer", src.referrer);
            http.setDefaultRequestProperties(headers);
        }
        DefaultMediaSourceFactory msf = new DefaultMediaSourceFactory(this)
                .setDataSourceFactory(http);
        if (player != null) {
            player.removeListener(playerListener);
            player.release();
            player = null;
        }
        player = new ExoPlayer.Builder(this).setMediaSourceFactory(msf).build();
        player.addListener(playerListener);
        PlayerView pv = findViewById(R.id.playerView);
        pv.setPlayer(player);
        player.setMediaItem(MediaItem.fromUri(src.url));
        player.prepare();
        player.play();
    }

    private void switchSource() {
        if (sources.size() <= 1) {
            Toast.makeText(this, "该频道只有 1 个源", Toast.LENGTH_SHORT).show();
            return;
        }
        sourceIndex = (sourceIndex + 1) % sources.size();
        retryCount = 0;
        failedSources = 0;
        updateSourceUi();
        playCurrent();
        showBarTemporarily();
        Toast.makeText(this, "已切到源 " + (sourceIndex + 1) + "/" + sources.size(), Toast.LENGTH_SHORT).show();
    }

    private void updateSourceUi() {
        if (sourceLabel == null || sourceBtn == null) return;
        int n = sources.size();
        if (n <= 1) {
            sourceLabel.setText(n == 0 ? "无可用源" : "源 1/1");
            sourceBtn.setText("换源");
            sourceBtn.setAlpha(0.45f);
            sourceBtn.setEnabled(false);
        } else {
            sourceLabel.setText("源 " + (sourceIndex + 1) + "/" + n);
            sourceBtn.setText("换源 " + (sourceIndex + 1) + "/" + n);
            sourceBtn.setAlpha(1f);
            sourceBtn.setEnabled(true);
        }
    }

    private void toggleFullscreen() {
        isFullscreen = !isFullscreen;
        setRequestedOrientation(isFullscreen
                ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                : (normalOrientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                        ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
        ((TextView) findViewById(R.id.fullscreenBtn)).setText(isFullscreen ? "退出全屏" : "全屏");
        showBarTemporarily();
    }

    private void showBarTemporarily() {
        handler.removeCallbacks(hideBar);
        topBar.animate().alpha(1f).setDuration(200).start();
        if (bottomBar != null && bottomBar.getVisibility() == View.VISIBLE) {
            bottomBar.animate().alpha(1f).setDuration(200).start();
        }
        handler.postDelayed(hideBar, 3000);
    }

    private void updateNowNext() {
        if (bottomBar == null) return;
        String now = findNow(epgPrograms, channelId);
        String next = findNext(epgPrograms, channelId);
        ((TextView) findViewById(R.id.playerNow)).setText(now == null ? "" : now);
        ((TextView) findViewById(R.id.playerNext)).setText(next == null ? "" : next);
        boolean show = now != null || next != null;
        if (show) {
            if (bottomBar.getVisibility() != View.VISIBLE) {
                bottomBar.setVisibility(View.VISIBLE);
                bottomBar.setAlpha(1f);
            }
        } else {
            bottomBar.setVisibility(View.GONE);
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            finish();
            return true;
        }
        showBarTemporarily();
        return super.onKeyDown(keyCode, event);
    }

    private static String stamp12(String raw) {
        return raw != null && raw.length() >= 12 ? raw.substring(0, 12) : "";
    }

    private String nowStamp() {
        return new SimpleDateFormat("yyyyMMddHHmm", Locale.ROOT).format(new Date());
    }

    private String findNow(List<Program> ps, String cid) {
        if (cid == null || ps == null) return null;
        String now = nowStamp();
        for (Program p : ps) {
            if (!cid.equals(p.channelId)) continue;
            String s = stamp12(p.start);
            String e = stamp12(p.end);
            if (s.isEmpty() || e.isEmpty()) continue;
            if (s.compareTo(now) <= 0 && now.compareTo(e) < 0) return p.title;
        }
        return null;
    }

    /** 下一档节目；当天显示 "HH:mm 标题"，跨天加日期。 */
    private String findNext(List<Program> ps, String cid) {
        if (cid == null || ps == null) return null;
        String now = nowStamp();
        Program best = null;
        String bestStart = null;
        for (Program p : ps) {
            if (!cid.equals(p.channelId)) continue;
            String s = stamp12(p.start);
            if (s.isEmpty() || s.compareTo(now) <= 0) continue;
            if (bestStart == null || s.compareTo(bestStart) < 0) {
                bestStart = s;
                best = p;
            }
        }
        if (best == null) return null;
        String hm = bestStart.substring(8, 10) + ":" + bestStart.substring(10, 12);
        String day = bestStart.substring(4, 8);
        String today = now.substring(4, 8);
        String prefix = day.equals(today)
                ? hm
                : bestStart.substring(4, 6) + "-" + bestStart.substring(6, 8) + " " + hm;
        return prefix + " " + best.title;
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        isFullscreen = newConfig.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        ((TextView) findViewById(R.id.fullscreenBtn)).setText(isFullscreen ? "退出全屏" : "全屏");
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (resumeOnResume && player != null) {
            resumeOnResume = false;
            player.play();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        resumeOnResume = player != null && player.isPlaying();
        if (player != null) player.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        if (player != null) {
            player.removeListener(playerListener);
            player.release();
            player = null;
        }
    }
}
