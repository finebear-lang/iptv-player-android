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
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

import java.util.ArrayList;
import java.util.List;

public class PlayerActivity extends AppCompatActivity {

    private ExoPlayer player;
    private int retryCount = 0;
    private LinearLayout topBar;
    private LinearLayout bottomBar;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideBar = () -> {
        topBar.animate().alpha(0f).setDuration(400).start();
        if (bottomBar != null) bottomBar.animate().alpha(0f).setDuration(400).start();
    };

    /** 该频道的全部源。只有一个时「换源」按钮置灰。 */
    private List<String> sources = new ArrayList<>();
    private int sourceIndex = 0;
    private TextView sourceBtn;
    private TextView sourceLabel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);

        String name = getIntent().getStringExtra("name");
        String id = getIntent().getStringExtra("id");
        ((TextView) findViewById(R.id.playerTitle)).setText(name);

        // 源列表：新版本传 urls，旧参数 url 作为兜底
        ArrayList<String> urls = getIntent().getStringArrayListExtra("urls");
        if (urls != null && !urls.isEmpty()) {
            sources = new ArrayList<>(urls);
        } else {
            String single = getIntent().getStringExtra("url");
            if (single != null && !single.isEmpty()) sources.add(single);
        }
        sourceIndex = 0;

        String cache = Loader.readCacheString(this, "epg.xml");
        java.util.List<Program> ps = EpgParser.parse(cache);
        String now = findNow(ps, id);
        String next = findNext(ps, id);
        ((TextView) findViewById(R.id.playerNow)).setText(now == null ? "" : now);
        ((TextView) findViewById(R.id.playerNext)).setText(next == null ? "" : next);
        // 完全没有节目信息时，把整条信息条隐掉，别留个空壳
        bottomBar = findViewById(R.id.playerBottomBar);
        if (now == null && next == null) {
            bottomBar.setAlpha(0f);
            bottomBar.setVisibility(View.GONE);
        }

        topBar = findViewById(R.id.playerTopBar);
        sourceLabel = findViewById(R.id.playerSource);
        sourceBtn = findViewById(R.id.sourceBtn);
        updateSourceUi();

        TextView fullBtn = findViewById(R.id.fullscreenBtn);
        isFullscreen = getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        fullBtn.setText(isFullscreen ? "退出全屏" : "全屏");
        fullBtn.setOnClickListener(v -> toggleFullscreen());

        sourceBtn.setOnClickListener(v -> switchSource());

        player = new ExoPlayer.Builder(this).build();
        player.addListener(new androidx.media3.common.Player.Listener() {
            @Override
            public void onIsPlayingChanged(boolean playing) {
                if (playing) retryCount = 0;
            }

            @Override
            public void onPlayerError(PlaybackException e) {
                // 临时性中断（分片超时/403）自动重试；重试两次仍失败且有多源时，自动换源
                if (retryCount < 2 && !sources.isEmpty()) {
                    retryCount++;
                    handler.postDelayed(() -> {
                        if (player == null) return;
                        if (sources.size() > 1 && retryCount == 2) {
                            sourceIndex = (sourceIndex + 1) % sources.size();
                            updateSourceUi();
                        }
                        playCurrent();
                    }, 1500);
                } else {
                    Toast.makeText(PlayerActivity.this,
                            sources.size() > 1 ? "该频道所有源都播放失败" : "该频道暂时无法播放，请换个频道试试",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
        PlayerView pv = findViewById(R.id.playerView);
        pv.setPlayer(player);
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
        if (player == null || sources.isEmpty()) return;
        String url = sources.get(sourceIndex);
        player.setMediaItem(MediaItem.fromUri(url));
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

    private boolean isFullscreen = false;

    private void toggleFullscreen() {
        isFullscreen = !isFullscreen;
        setRequestedOrientation(isFullscreen
                ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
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

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            finish();
            return true;
        }
        showBarTemporarily();
        return super.onKeyDown(keyCode, event);
    }

    private String findNow(java.util.List<Program> ps, String cid) {
        if (cid == null) return null;
        int cm = nowMinutes();
        for (Program p : ps) {
            if (!cid.equals(p.channelId)) continue;
            if (!isToday(p.start)) continue;
            int sm = minutesOf(p.start);
            int em = minutesOf(p.end);
            if (sm < 0 || em < 0) continue;
            if (cm >= sm && cm < em) return p.title;
        }
        return null;
    }

    /** 下一档节目，格式 "16:50 足球之夜"；当天已无节目则返回 null。 */
    private String findNext(java.util.List<Program> ps, String cid) {
        if (cid == null) return null;
        int cm = nowMinutes();
        Program best = null;
        int bestStart = Integer.MAX_VALUE;
        for (Program p : ps) {
            if (!cid.equals(p.channelId)) continue;
            if (!isToday(p.start)) continue;
            int sm = minutesOf(p.start);
            if (sm < 0 || sm <= cm) continue;
            if (sm < bestStart) {
                bestStart = sm;
                best = p;
            }
        }
        if (best == null) return null;
        String t = EpgParser.fmtTime(best.start);
        return t.isEmpty() ? best.title : t + " " + best.title;
    }

    private int nowMinutes() {
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("HHmm", java.util.Locale.getDefault());
        String cur = sdf.format(new java.util.Date());
        return Integer.parseInt(cur.substring(0, 2)) * 60 + Integer.parseInt(cur.substring(2));
    }

    /** XMLTV 时间 20261130193000 -> 当天分钟数；无效返回 -1。 */
    private int minutesOf(String raw) {
        String hm = EpgParser.fmtTime(raw).replace(":", "");
        if (hm.length() < 4) return -1;
        try {
            return Integer.parseInt(hm.substring(0, 2)) * 60 + Integer.parseInt(hm.substring(2));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** start 的前 8 位是 yyyyMMdd，只取今天的节目，避免把明天的算进来。 */
    private boolean isToday(String raw) {
        if (raw == null || raw.length() < 8) return false;
        java.text.SimpleDateFormat d = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault());
        return raw.startsWith(d.format(new java.util.Date()));
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        isFullscreen = newConfig.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        ((TextView) findViewById(R.id.fullscreenBtn)).setText(isFullscreen ? "退出全屏" : "全屏");
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (player != null) player.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(hideBar);
        if (player != null) player.release();
    }
}
