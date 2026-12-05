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

public class PlayerActivity extends AppCompatActivity {

    private ExoPlayer player;
    private int retryCount = 0;
    private LinearLayout topBar;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideBar = () -> topBar.animate().alpha(0f).setDuration(400).start();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);

        String name = getIntent().getStringExtra("name");
        String url = getIntent().getStringExtra("url");
        ((TextView) findViewById(R.id.playerTitle)).setText(name);

        String id = getIntent().getStringExtra("id");
        String cache = Loader.readCacheString(this, "epg.xml");
        java.util.List<Program> ps = EpgParser.parse(cache);
        String now = findNow(ps, id);
        ((TextView) findViewById(R.id.playerNow)).setText(now == null ? "" : now);

        topBar = findViewById(R.id.playerTopBar);

        TextView fullBtn = findViewById(R.id.fullscreenBtn);
        isFullscreen = getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        fullBtn.setText(isFullscreen ? "退出全屏" : "全屏");
        fullBtn.setOnClickListener(v -> toggleFullscreen());

        player = new ExoPlayer.Builder(this).build();
        player.addListener(new androidx.media3.common.Player.Listener() {
            @Override
            public void onIsPlayingChanged(boolean playing) {
                if (playing) retryCount = 0;
            }

            @Override
            public void onPlayerError(PlaybackException e) {
                // 临时性中断（分片超时/403）自动重试，最多2次；都失败才提示
                if (retryCount < 2 && url != null && !url.isEmpty()) {
                    retryCount++;
                    handler.postDelayed(() -> {
                        if (player != null) {
                            player.setMediaItem(MediaItem.fromUri(url));
                            player.prepare();
                            player.play();
                        }
                    }, 1500);
                } else {
                    Toast.makeText(PlayerActivity.this, "该频道暂时无法播放，请换个频道试试", Toast.LENGTH_SHORT).show();
                }
            }
        });
        PlayerView pv = findViewById(R.id.playerView);
        pv.setPlayer(player);
        // 拦截触摸：重现标题栏后再自动隐藏
        pv.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) showBarTemporarily();
            return false;
        });
        if (url != null && !url.isEmpty()) {
            player.setMediaItem(MediaItem.fromUri(url));
            player.prepare();
            player.play();
        }
        // 播放开始 5 秒后自动淡出标题栏
        handler.postDelayed(hideBar, 5000);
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
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("HHmm", java.util.Locale.getDefault());
        String cur = sdf.format(new java.util.Date());
        int cm = Integer.parseInt(cur.substring(0, 2)) * 60 + Integer.parseInt(cur.substring(2));
        for (Program p : ps) {
            if (!cid.equals(p.channelId)) continue;
            String s = EpgParser.fmtTime(p.start).replace(":", "");
            String e = EpgParser.fmtTime(p.end).replace(":", "");
            if (s.isEmpty() || e.isEmpty()) continue;
            int sm = Integer.parseInt(s.substring(0, 2)) * 60 + Integer.parseInt(s.substring(2));
            int em = Integer.parseInt(e.substring(0, 2)) * 60 + Integer.parseInt(e.substring(2));
            if (cm >= sm && cm < em) return p.title;
        }
        return null;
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
