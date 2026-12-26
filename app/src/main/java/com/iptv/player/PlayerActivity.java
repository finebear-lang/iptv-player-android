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

import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.ui.PlayerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@OptIn(markerClass = UnstableApi.class)
public class PlayerActivity extends AppCompatActivity {

    private static final long NOW_REFRESH_MS = 30 * 1000L;

    private ExoPlayer player;
    private int retryCount = 0;
    private int failedSources = 0;
    private LinearLayout topBar;
    private LinearLayout bottomBar;
    private final Handler handler = new Handler(Looper.getMainLooper());
    /** 隐藏后的顶/底栏不可点击、不可获得焦点。 */
    private boolean barsHidden = false;
    private boolean showBottomBar = false;

    private final Runnable hideBar = () -> {
        if (isFinishing() || isDestroyed()) return;
        barsHidden = true;
        topBar.animate().alpha(0f).setDuration(400).withEndAction(() -> {
            if (barsHidden && topBar != null) topBar.setVisibility(View.INVISIBLE);
        }).start();
        if (bottomBar != null && bottomBar.getVisibility() == View.VISIBLE) {
            bottomBar.animate().alpha(0f).setDuration(400).withEndAction(() -> {
                if (barsHidden && bottomBar != null && bottomBar.getVisibility() != View.GONE) {
                    bottomBar.setVisibility(View.INVISIBLE);
                }
            }).start();
        }
    };
    private final Runnable refreshPrograms = new Runnable() {
        @Override public void run() {
            updateNowNext();
            handler.postDelayed(this, NOW_REFRESH_MS);
        }
    };

    /** 该频道的全部源。只有一个时「换源」按钮置灰；赛事直播（websports）单源也能手动选线路。 */
    private final List<Source> sources = new ArrayList<>();
    private int sourceIndex = 0;
    private TextView sourceBtn;
    private TextView sourceLabel;
    /** 赛事直播频道（/relay/websports-<id>.m3u8）：服务端同时探到多条 CDN 线路，可手动切换。 */
    private boolean singleSourceLines = false;
    private final List<RelayLines.Option> lineOptions = new ArrayList<>();
    /** 服务端 lines=1 返回的当前激活线路 key（用于弹窗勾选与摘要）。 */
    private String serverActiveLine = "";
    private String forcedLine = "";
    private boolean linesLoading = false;
    private boolean showLinesWhenReady = false;
    private String channelId;
    private String channelName;
    /** 该频道是广播（#EXTINF radio="true"）：默认订阅里地址无后缀，ExoPlayer 按后缀猜格式会猜错。 */
    private boolean isRadio = false;
    /** 已确认是连续音频（非 HLS）的广播源（代理地址）：记住后直接走普通流，不再先按 HLS 失败一次。 */
    private final java.util.Set<String> radioProgressiveUrls = new java.util.HashSet<>();
    /** 已确认是 HLS 清单的广播源（代理地址）：探测后直接按 HLS 播放。 */
    private final java.util.Set<String> radioHlsUrls = new java.util.HashSet<>();
    /** 每次 playCurrent 的序号：异步探测返回时用来丢弃过期结果。 */
    private int playSeq = 0;
    private boolean activityResumed = false;
    private boolean pendingPlayOnResume = false;
    /** 非广播失败重试/换源的序号：手动换源或生命周期变化后旧回调自动失效。 */
    private int pendingRetrySeq = -1;
    /** 后台期间出错时先记下，回到前台再补排重试（onStop 会取消已排的回调）。 */
    private boolean pendingRetryOnResume = false;
    private final Runnable retryTask = () -> {
        if (isFinishing() || isDestroyed() || player == null) return;
        if (pendingRetrySeq != playSeq) return;
        pendingRetrySeq = -1;
        if (!activityResumed) {
            pendingRetryOnResume = true;
            return;
        }
        playCurrent();
    };
    /** 广播断线自愈：连续流/HLS 结束、出错或卡缓冲超时后自动重连（1/2/4/8 秒退避）。 */
    private boolean radioReconnecting = false;
    private boolean radioReconnectPending = false;
    private int radioReconnectAttempt = 0;
    private int radioSourceFailures = 0;
    private long radioBufferingSince = 0;
    private boolean radioResumed = true;
    private final Runnable radioReconnectTask = new Runnable() {
        @Override public void run() {
            radioReconnectPending = false;
            if (isRadio && radioResumed && !isFinishing() && !isDestroyed()) playCurrent();
        }
    };
    private final Runnable radioWatchdog = new Runnable() {
        @Override public void run() {
            if (isRadio && player != null && radioResumed && !isFinishing() && !isDestroyed()
                    && player.getPlaybackState() == Player.STATE_BUFFERING && !player.isPlaying()
                    && radioBufferingSince > 0 && !radioReconnectPending
                    && android.os.SystemClock.elapsedRealtime() - radioBufferingSince > 15000) {
                // 卡在缓冲超过 15 秒（上游抖动/线路不稳）：清掉类型缓存重新探测并重连
                String curUrl = sources.isEmpty() ? null : radioPlayUrl(sources.get(sourceIndex).url);
                radioProgressiveUrls.remove(curUrl);
                radioHlsUrls.remove(curUrl);
                scheduleRadioReconnect();
            }
            handler.postDelayed(this, 2000);
        }
    };
    /** 广播可视化面板与状态文字。 */
    private View radioPanel;
    private TextView radioState;
    private RadioVisualizerView radioVisualizer;
    private EpgGuide guide = EpgGuide.EMPTY;
    private ContentRepository repo;
    private final ContentRepository.Observer contentObserver = () -> {
        if (repo != null) guide = repo.guide();
        updateNowNext();
    };
    private boolean isFullscreen = false;
    private int normalOrientation;
    private boolean tabletLike;
    private boolean resumeOnResume = false;
    private final androidx.media3.common.Player.Listener playerListener =
            new androidx.media3.common.Player.Listener() {
                @Override
                public void onIsPlayingChanged(boolean playing) {
                    if (playing) {
                        retryCount = 0;
                        failedSources = 0;
                        if (isRadio) {
                            radioReconnecting = false;
                            radioReconnectAttempt = 0;
                            radioSourceFailures = 0;
                            radioBufferingSince = 0;
                        }
                    }
                    if (isRadio) updateRadioStateUi();
                }

                @Override
                public void onPlaybackStateChanged(int playbackState) {
                    if (isRadio) {
                        if (playbackState == Player.STATE_BUFFERING) {
                            if (radioBufferingSince == 0) radioBufferingSince = android.os.SystemClock.elapsedRealtime();
                        } else {
                            radioBufferingSince = 0;
                        }
                        if (playbackState == Player.STATE_ENDED) scheduleRadioReconnect();
                        updateRadioStateUi();
                    }
                }

                @Override
                public void onPlayerError(PlaybackException e) {
                    if (sources.isEmpty()) return;
                    Source cur = sources.get(sourceIndex);
                    String curUrl = isRadio ? radioPlayUrl(cur.url) : cur.url;
                    if (isRadio && radioReconnectPending) return;
                    // 广播优先按 HLS 播；若这个台其实是连续音频流（清单解析/格式类错误），退回普通流重试并记住。
                    if (isRadio && !radioProgressiveUrls.contains(curUrl) && isFormatError(e)) {
                        radioProgressiveUrls.add(curUrl);
                        radioHlsUrls.remove(curUrl);
                        retryCount = 0;
                        scheduleRadioReconnect();
                        return;
                    }
                    if (isRadio) {
                        // 广播出错（连不上/清单取不到/流断开）：清掉类型缓存重新探测。
                        // 同一源连续失败 2 次且有备用源时换到下一源，避免第一源坏了就一直重连它。
                        radioProgressiveUrls.remove(curUrl);
                        radioHlsUrls.remove(curUrl);
                        radioSourceFailures++;
                        if (radioSourceFailures >= 2 && sources.size() > 1) {
                            sourceIndex = (sourceIndex + 1) % sources.size();
                            radioSourceFailures = 0;
                            radioReconnectAttempt = 0;
                            retryCount = 0;
                            updateSourceUi();
                            Toast.makeText(PlayerActivity.this,
                                    "广播线路失败，已换到源 " + (sourceIndex + 1) + "/" + sources.size(),
                                    Toast.LENGTH_SHORT).show();
                            scheduleRadioReconnect();
                            return;
                        }
                        scheduleRadioReconnect();
                        return;
                    }
                    int action = RelayLines.nextErrorAction(
                            singleSourceLines, forcedLine, retryCount, failedSources, sources.size());
                    if (action == RelayLines.ACTION_RETRY) {
                        retryCount++;
                        scheduleRetry(1500);
                    } else if (action == RelayLines.ACTION_FALLBACK_AUTO) {
                        // 手动选的线路重试两次仍失败：清掉强制线路回退自动选线，并刷新旧线路列表
                        forcedLine = "";
                        retryCount = 0;
                        failedSources = 0;
                        lineOptions.clear();
                        serverActiveLine = "";
                        updateSourceUi();
                        refreshLineOptionsQuietly();
                        Toast.makeText(PlayerActivity.this,
                                "所选线路播放失败，已回退自动选线", Toast.LENGTH_SHORT).show();
                        scheduleRetry(600);
                    } else if (action == RelayLines.ACTION_NEXT_SOURCE) {
                        // 当前源重试两次仍失败 -> 自动换下一个源
                        failedSources++;
                        sourceIndex = (sourceIndex + 1) % sources.size();
                        retryCount = 0;
                        updateSourceUi();
                        Toast.makeText(PlayerActivity.this,
                                "线路失败，已换到源 " + (sourceIndex + 1) + "/" + sources.size(),
                                Toast.LENGTH_SHORT).show();
                        scheduleRetry(800);
                    } else if (singleSourceLines) {
                        // 单源赛事直播：线路列表可能已过期，清缓存并后台重新查询
                        lineOptions.clear();
                        serverActiveLine = "";
                        updateSourceUi();
                        refreshLineOptionsQuietly();
                        Toast.makeText(PlayerActivity.this,
                                "该直播线路暂时无法播放，请稍后重试", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(PlayerActivity.this,
                                sources.size() > 1 ? "该频道所有源都播放失败" : "该频道暂时无法播放，请换个频道试试",
                                Toast.LENGTH_SHORT).show();
                    }
                }
            };

    private void scheduleRetry(long delayMs) {
        pendingRetrySeq = playSeq;
        handler.removeCallbacks(retryTask);
        handler.postDelayed(retryTask, delayMs);
    }

    private void cancelPendingRetry() {
        pendingRetrySeq = -1;
        handler.removeCallbacks(retryTask);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);

        channelName = getIntent().getStringExtra("name");
        String name = channelName;
        channelId = getIntent().getStringExtra("id");
        isRadio = getIntent().getBooleanExtra("radio", false);
        ((TextView) findViewById(R.id.playerTitle)).setText(name);
        if (isRadio) setupRadioUi(name);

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
        if (sources.size() == 1) {
            java.util.regex.Matcher wm = java.util.regex.Pattern
                    .compile("/relay/(websports-\\d+)\\.m3u8")
                    .matcher(sources.get(0).url);
            singleSourceLines = wm.find();
        }

        topBar = findViewById(R.id.playerTopBar);
        bottomBar = findViewById(R.id.playerBottomBar);
        if (isRadio && bottomBar != null) {
            bottomBar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if ((b - t) != (ob - ot)) updateRadioBottomInset();
            });
        }
        sourceLabel = findViewById(R.id.playerSource);
        sourceBtn = findViewById(R.id.sourceBtn);
        updateSourceUi();

        normalOrientation = getResources().getConfiguration().orientation;
        tabletLike = getResources().getConfiguration().smallestScreenWidthDp >= 600;
        TextView fullBtn = findViewById(R.id.fullscreenBtn);
        isFullscreen = normalOrientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        fullBtn.setText(isFullscreen ? "退出全屏" : "全屏");
        fullBtn.setOnClickListener(v -> toggleFullscreen());
        sourceBtn.setOnClickListener(v -> onSourceButton());

        repo = ContentRepository.get(this);
        guide = repo.guide();
        repo.addObserver(contentObserver);
        updateNowNext();

        PlayerView pv = findViewById(R.id.playerView);
        // 关掉 Media3 自带的控制条，否则会和自绘的顶栏/信息条抢画面
        pv.setUseController(false);
        // 拦截触摸：重现标题栏后再自动隐藏
        pv.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) showBarTemporarily();
            return false;
        });

        playCurrent();
        // 赛事直播单源频道：开始播放后顺手预取可用线路列表，用户点「换源」时能立刻弹出来
        if (singleSourceLines) {
            handler.postDelayed(this::prefetchInPlayLines, 1500);
        }
        // 播放开始 5 秒后自动淡出标题栏（广播模式顶栏常显）
        if (!isRadio) handler.postDelayed(hideBar, 5000);
    }

    private void playCurrent() {
        if (sources.isEmpty()) return;
        cancelPendingRetry();
        final int seq = ++playSeq;
        final Source src = sources.get(sourceIndex);
        String urlForPlay = src.url;
        if (singleSourceLines && !forcedLine.isEmpty()) {
            urlForPlay = RelayLines.appendLineParam(urlForPlay, forcedLine);
        }
        final String playUrl = isRadio ? radioPlayUrl(urlForPlay) : urlForPlay;
        if (isRadio && !radioProgressiveUrls.contains(playUrl) && !radioHlsUrls.contains(playUrl)) {
            // 首次遇到该广播源：先用极小请求看 Content-Type 判定是 HLS 清单还是连续音频流（MP3/AAC）。
            // 不探测的话，连续音频会被 HLS 解析器当成清单硬读，实测要 40 秒才报错回退。
            if (radioState != null) radioState.setText(radioReconnecting ? "信号中断，正在重连…" : "正在识别广播源…");
            if (radioVisualizer != null) {
                radioVisualizer.setBuffering(true);
                radioVisualizer.setActive(false);
            }
            new Thread(() -> {
                boolean progressive = probeRadioProgressive(playUrl, src);
                handler.post(() -> {
                    if (seq != playSeq || isFinishing() || isDestroyed()) return;
                    if (!activityResumed) {
                        // 退后台期间探测完成：先记住结果，回到前台再播放，避免后台出声
                        pendingPlayOnResume = true;
                        return;
                    }
                    if (progressive) radioProgressiveUrls.add(playUrl);
                    else radioHlsUrls.add(playUrl);
                    playCurrent();
                });
            }, "radio-probe").start();
            return;
        }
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
        radioBufferingSince = 0;
        AudioAttributes audioAttrs = new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(isRadio ? C.AUDIO_CONTENT_TYPE_SPEECH : C.AUDIO_CONTENT_TYPE_MOVIE)
                .build();
        player = new ExoPlayer.Builder(this)
                .setMediaSourceFactory(msf)
                .setAudioAttributes(audioAttrs, true)
                .setHandleAudioBecomingNoisy(true)
                .build();
        player.addListener(playerListener);
        PlayerView pv = findViewById(R.id.playerView);
        pv.setPlayer(player);
        boolean progressiveRadio = isRadio && radioProgressiveUrls.contains(playUrl);
        if (isRadio && !progressiveRadio) {
            // 广播统一走北京服务器 /proxy/ 转发：清单/分片/连续流都由服务器代理，避免手机直连上游 CDN 慢或 TLS 不通导致卡顿。
            player.setMediaSource(new HlsMediaSource.Factory(http)
                    .createMediaSource(MediaItem.fromUri(playUrl)));
        } else if (progressiveRadio) {
            // 连续音频流（非 HLS，如中国之声的 MP3 直播源）：走普通渐进流，并记住该源下次直接走这里。
            player.setMediaSource(new ProgressiveMediaSource.Factory(http)
                    .createMediaSource(MediaItem.fromUri(playUrl)));
        } else {
            player.setMediaItem(MediaItem.fromUri(playUrl));
        }
        player.prepare();
        player.play();
        if (isRadio) updateRadioStateUi();
    }

    /** 探测广播代理地址的实际类型：true = 连续音频流（走 ProgressiveMediaSource），false = 按 HLS 处理。 */
    private static boolean probeRadioProgressive(String url, Source src) {
        java.net.HttpURLConnection conn = null;
        try {
            conn = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(8000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestMethod("GET");
            if (src != null && !src.userAgent.isEmpty()) conn.setRequestProperty("User-Agent", src.userAgent);
            if (src != null && !src.referrer.isEmpty()) conn.setRequestProperty("Referer", src.referrer);
            int code = conn.getResponseCode();
            String ct = conn.getContentType();
            if (code >= 200 && code < 400 && ct != null) {
                String lc = ct.toLowerCase(java.util.Locale.ROOT);
                if (lc.contains("mpegurl") || lc.contains("m3u")) return false;
                if (lc.startsWith("audio/") || lc.startsWith("video/") || lc.contains("octet-stream")) return true;
            }
            return false;
        } catch (Exception e) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** 广播改写成北京服务器全代理地址：/PASS/radio-xxx → /PASS/proxy/radio-xxx.m3u8（服务器按源类型回 HLS 清单或连续音频）。 */
    private static String radioPlayUrl(String url) {
        if (url == null) return null;
        String u = url;
        int q = u.indexOf('?');
        if (q >= 0) u = u.substring(0, q);
        int slash = u.lastIndexOf('/');
        if (slash < 0) return url;
        String seg = u.substring(slash + 1);
        int dot = seg.indexOf('.');
        if (dot > 0) seg = seg.substring(0, dot);
        if (!seg.startsWith("radio-") || u.contains("/proxy/") || u.contains("/relay/")) return url;
        return u.substring(0, slash + 1) + "proxy/" + seg + ".m3u8";
    }

    /** 广播模式：隐藏视频黑屏，显示声波/频谱可视化面板与台名，标题栏常显。 */
    private void setupRadioUi(String name) {
        radioPanel = findViewById(R.id.radioPanel);
        radioVisualizer = findViewById(R.id.radioVisualizer);
        radioState = findViewById(R.id.radioState);
        if (radioPanel == null) return;
        radioPanel.setVisibility(View.VISIBLE);
        TextView rn = findViewById(R.id.radioName);
        if (rn != null && name != null) rn.setText(name);
        View fv = findViewById(R.id.playerView);
        if (fv != null) fv.setVisibility(View.INVISIBLE);
        View full = findViewById(R.id.fullscreenBtn);
        if (full != null) full.setVisibility(View.GONE);
        radioPanel.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (!isRadio) return;
            if ((r - l) != (or - ol) || (b - t) != (ob - ot)) {
                positionRadioTextNow();
                updateRadioBottomInset();
            }
        });
        positionRadioText();
        updateRadioStateUi();
    }

    /** 按当前已完成的布局尺寸摆放台名/状态块。 */
    private void positionRadioTextNow() {
        if (radioPanel == null) return;
        View block = findViewById(R.id.radioText);
        if (block == null) return;
        int ph = radioPanel.getHeight();
        if (ph <= 0) return;
        boolean land = radioPanel.getWidth() > ph * 1.15f;
        float y = ph * (land ? 0.56f : 0.55f) - block.getHeight() / 2f;
        block.setTranslationY(Math.max(0f, y));
    }

    private void positionRadioText() {
        if (radioPanel == null) return;
        radioPanel.post(this::positionRadioTextNow);
    }

    private void updateRadioBottomInset() {
        if (!isRadio || radioVisualizer == null || bottomBar == null) return;
        bottomBar.post(() -> {
            if (radioVisualizer == null) return;
            int inset = bottomBar.getVisibility() == View.VISIBLE ? bottomBar.getHeight() : 0;
            radioVisualizer.setBottomInset(inset);
        });
    }

    /** 广播断线/出错/卡缓冲时安排重连：1/2/4/8 秒退避，成功后次数清零。 */
    private void scheduleRadioReconnect() {
        if (!isRadio || isFinishing() || isDestroyed()) return;
        radioReconnecting = true;
        radioBufferingSince = 0;
        if (radioReconnectPending) {
            updateRadioStateUi();
            return;
        }
        radioReconnectPending = true;
        long delay = Math.min(8000L, 1000L << Math.min(radioReconnectAttempt, 3));
        radioReconnectAttempt++;
        handler.removeCallbacks(radioReconnectTask);
        handler.postDelayed(radioReconnectTask, delay);
        updateRadioStateUi();
    }

    /** 刷新广播状态文字与可视化动画节奏。 */
    private void updateRadioStateUi() {
        if (!isRadio || radioState == null || radioVisualizer == null) return;
        if (radioReconnecting) {
            radioState.setText("信号中断，正在重连…");
            radioVisualizer.setBuffering(true);
            radioVisualizer.setActive(false);
            return;
        }
        int st = player == null ? Player.STATE_IDLE : player.getPlaybackState();
        boolean playing = player != null && player.isPlaying();
        if (st == Player.STATE_READY && playing) {
            radioState.setText("正在播放 · 广播");
            radioVisualizer.setBuffering(false);
        } else if (st == Player.STATE_READY) {
            radioState.setText("已暂停");
            radioVisualizer.setBuffering(false);
        } else if (st == Player.STATE_ENDED) {
            radioState.setText("播放结束");
            radioVisualizer.setBuffering(false);
        } else {
            radioState.setText(st == Player.STATE_BUFFERING ? "缓冲中…" : "正在连接…");
            radioVisualizer.setBuffering(true);
        }
        radioVisualizer.setActive(playing);
    }

    /** 是否属于「格式不对」类错误（清单/容器解析失败、Content-Type 不是清单）：只有这类才可能是非 HLS 广播。 */
    private static boolean isFormatError(PlaybackException e) {
        switch (e.errorCode) {
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED:
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED:
            case PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED:
            case PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED:
            case PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE:
                return true;
            default:
                return false;
        }
    }

    private void switchSource() {
        if (sources.size() <= 1) {
            Toast.makeText(this, "该频道只有 1 个源", Toast.LENGTH_SHORT).show();
            return;
        }
        cancelPendingRetry();
        sourceIndex = (sourceIndex + 1) % sources.size();
        retryCount = 0;
        failedSources = 0;
        radioReconnecting = false;
        radioReconnectPending = false;
        radioReconnectAttempt = 0;
        radioSourceFailures = 0;
        handler.removeCallbacks(radioReconnectTask);
        updateSourceUi();
        playCurrent();
        showBarTemporarily();
        Toast.makeText(this, "已切到源 " + (sourceIndex + 1) + "/" + sources.size(), Toast.LENGTH_SHORT).show();
    }

    /** 顶栏「换源」：多源频道循环切换；赛事直播单源频道弹出可用线路列表。 */
    private void onSourceButton() {
        if (sources.size() > 1) {
            switchSource();
            return;
        }
        if (!singleSourceLines) {
            Toast.makeText(this, "该频道只有 1 个源", Toast.LENGTH_SHORT).show();
            return;
        }
        // 每次点「换源」都重新查一次 lines=1，避免服务端线路已变化/某条 CDN 挂掉后只弹旧列表
        showLinesWhenReady = true;
        if (linesLoading) {
            Toast.makeText(this, "正在查询可用线路，请稍候…", Toast.LENGTH_SHORT).show();
            showBarTemporarily();
            return;
        }
        fetchLineOptions(true);
    }

    private void prefetchInPlayLines() {
        if (!singleSourceLines || isFinishing() || isDestroyed()) return;
        if (lineOptions.isEmpty() && !linesLoading) fetchLineOptions(false);
    }

    private void updateSourceUi() {
        if (sourceLabel == null || sourceBtn == null) return;
        int n = sources.size();
        if (n <= 1) {
            if (singleSourceLines) {
                sourceLabel.setText(lineSummaryText());
                sourceBtn.setText("换源");
                sourceBtn.setAlpha(1f);
                sourceBtn.setEnabled(true);
                return;
            }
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

    private String lineSummaryText() {
        if (lineOptions.isEmpty()) return "自动选线";
        if (forcedLine.isEmpty()) {
            int ai = activeIndex();
            return ai >= 0
                    ? "线路：自动（当前 " + lineOptions.get(ai).displayName() + "）"
                    : "线路：自动";
        }
        for (int i = 0; i < lineOptions.size(); i++) {
            if (lineOptions.get(i).key.equals(forcedLine)) return "线路：" + (i + 1) + "/" + lineOptions.size();
        }
        return "线路：自动";
    }

    /** 当前应高亮的线路下标：强制线路优先，否则取服务端 active 字段（或行内 active）。 */
    private int activeIndex() {
        if (lineOptions.isEmpty()) return -1;
        String want = !forcedLine.isEmpty() ? forcedLine : serverActiveLine;
        if (want != null && !want.isEmpty()) {
            for (int i = 0; i < lineOptions.size(); i++) {
                if (want.equals(lineOptions.get(i).key)) return i;
            }
        }
        for (int i = 0; i < lineOptions.size(); i++) {
            if (lineOptions.get(i).active) return i;
        }
        return -1;
    }

    /** 失败后后台静默刷新线路表，不弹提示、不自动弹窗。 */
    private void refreshLineOptionsQuietly() {
        if (!singleSourceLines || linesLoading || isFinishing() || isDestroyed() || sources.isEmpty()) return;
        fetchLineOptions(false);
    }

    /** 查询服务端线路列表（?lines=1），成功弹单选列表；带源配置的 UA/Referer，保留原 URL 参数。 */
    private void fetchLineOptions(boolean userAsked) {
        if (sources.isEmpty() || !singleSourceLines) return;
        linesLoading = true;
        if (userAsked) {
            sourceBtn.setEnabled(false);
            sourceBtn.setAlpha(0.6f);
            sourceBtn.setText("查询线路…");
            Toast.makeText(this, "正在查询可用线路，约 5~15 秒…", Toast.LENGTH_SHORT).show();
        }
        final Source src = sources.get(0);
        final String baseUrl = src.url;
        new Thread(() -> {
            RelayLines.Result result = null;
            String err = null;
            try {
                String text = httpGetText(RelayLines.linesQueryUrl(baseUrl), 22000, src);
                result = RelayLines.parse(text);
                if (!result.success) {
                    err = result.message.isEmpty() ? "服务端没有返回线路" : result.message;
                    result = null;
                }
            } catch (Exception e) {
                err = e.getMessage();
            }
            final RelayLines.Result fResult = result;
            final String fErr = err;
            handler.post(() -> {
                linesLoading = false;
                if (isFinishing() || isDestroyed()) return;
                if (fResult != null) {
                    lineOptions.clear();
                    lineOptions.addAll(fResult.lines);
                    serverActiveLine = fResult.active;
                }
                updateSourceUi();
                showBarTemporarily();
                if (showLinesWhenReady) {
                    showLinesWhenReady = false;
                    if (fResult == null) {
                        Toast.makeText(this, "线路查询失败：" + (fErr == null || fErr.isEmpty() ? "网络错误" : fErr), Toast.LENGTH_LONG).show();
                    } else if (fResult.lines.isEmpty()) {
                        Toast.makeText(this, "这场暂时没有查到可切换的线路", Toast.LENGTH_SHORT).show();
                    } else {
                        showLineDialog();
                    }
                }
            });
        }, "fetch-lines").start();
    }

    private void showLineDialog() {
        if (isFinishing() || isDestroyed() || lineOptions.isEmpty()) return;
        int activeIdx = activeIndex();
        final String[] items = new String[lineOptions.size() + 1];
        items[0] = "自动选择（推荐，自动挑最优线路）";
        int checked = activeIdx >= 0 ? activeIdx + 1 : 0;
        for (int i = 0; i < lineOptions.size(); i++) {
            RelayLines.Option o = lineOptions.get(i);
            String extra = o.windowSec >= 28 ? "（缓冲更足）" : "";
            String cur = i == activeIdx ? "（当前）" : "";
            items[i + 1] = "线路 " + (i + 1) + "：" + o.displayName() + cur
                    + " · " + o.qualityLabel() + " · " + o.windowLabel() + extra;
            if (!forcedLine.isEmpty() && o.key.equals(forcedLine)) checked = i + 1;
        }
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("选择播放线路")
                .setSingleChoiceItems(items, checked, (dialog, which) -> {
                    dialog.dismiss();
                    applyLine(which == 0 ? "" : lineOptions.get(which - 1).key, which);
                })
                .setNegativeButton("取消", null)
                .show();
        showBarTemporarily();
    }

    private void applyLine(String key, int which) {
        if (key.equals(forcedLine)) {
            updateSourceUi();
            return;
        }
        forcedLine = key;
        cancelPendingRetry();
        retryCount = 0;
        failedSources = 0;
        radioReconnecting = false;
        radioReconnectPending = false;
        radioReconnectAttempt = 0;
        radioSourceFailures = 0;
        handler.removeCallbacks(radioReconnectTask);
        updateSourceUi();
        playCurrent();
        showBarTemporarily();
        if (key.isEmpty()) {
            Toast.makeText(this, "已恢复自动选择线路", Toast.LENGTH_SHORT).show();
        } else {
            RelayLines.Option o = which > 0 && which <= lineOptions.size() ? lineOptions.get(which - 1) : null;
            String detail = o == null ? ""
                    : "（" + o.displayName() + " · " + o.qualityLabel() + " · " + o.windowLabel() + "）";
            Toast.makeText(this, "已切到线路 " + which + "/" + lineOptions.size() + detail, Toast.LENGTH_SHORT).show();
        }
    }

    private static String httpGetText(String url, int readTimeoutMs, Source src) throws Exception {
        java.net.HttpURLConnection conn = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
        try {
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(readTimeoutMs);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Accept", "application/json");
            // 与播放时 DefaultHttpDataSource 保持一致：带源配置里的 User-Agent / Referer
            if (src != null && !src.userAgent.isEmpty()) conn.setRequestProperty("User-Agent", src.userAgent);
            if (src != null && !src.referrer.isEmpty()) conn.setRequestProperty("Referer", src.referrer);
            int code = conn.getResponseCode();
            java.io.InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            if (is != null) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = is.read(buf)) > 0) {
                    if (bos.size() + n > 1024 * 1024) throw new IllegalStateException("线路响应过大");
                    bos.write(buf, 0, n);
                }
                is.close();
            }
            String text = bos.toString("UTF-8");
            if (code < 200 || code >= 300) {
                String msg = "";
                try {
                    RelayLines.Result parsed = RelayLines.parse(text);
                    if (!parsed.success && !parsed.message.startsWith("线路列表解析失败")) msg = parsed.message;
                } catch (Exception ignored) {
                }
                if (msg == null || msg.isEmpty()) {
                    msg = text == null ? "" : text.trim();
                    if (msg.length() > 80) msg = msg.substring(0, 80);
                }
                throw new IllegalStateException(msg.isEmpty() ? "服务端返回 " + code : msg);
            }
            return text;
        } finally {
            conn.disconnect();
        }
    }

    private void toggleFullscreen() {
        isFullscreen = !isFullscreen;
        int orientation;
        if (isFullscreen) {
            orientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
        } else if (normalOrientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                && !tabletLike) {
            // 手机先横屏再进播放页：退出全屏回到竖屏
            orientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        } else if (normalOrientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
            // 平板/电视本来就是横屏：交还给系统按传感器方向
            orientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        } else {
            orientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        }
        setRequestedOrientation(orientation);
        ((TextView) findViewById(R.id.fullscreenBtn)).setText(isFullscreen ? "退出全屏" : "全屏");
        showBarTemporarily();
    }

    private void showBarTemporarily() {
        handler.removeCallbacks(hideBar);
        barsHidden = false;
        topBar.setVisibility(View.VISIBLE);
        topBar.animate().alpha(1f).setDuration(200).start();
        if (bottomBar != null) {
            if (showBottomBar) {
                bottomBar.setVisibility(View.VISIBLE);
                bottomBar.animate().alpha(1f).setDuration(200).start();
            } else {
                bottomBar.setVisibility(View.GONE);
            }
        }
        if (isRadio) updateRadioBottomInset();
        if (!isRadio) handler.postDelayed(hideBar, 3000);
    }

    private void updateNowNext() {
        if (bottomBar == null) return;
        String nowStamp = nowStamp();
        Program cur = guide.current(channelId, channelName, nowStamp);
        Program next = guide.next(channelId, channelName, nowStamp);
        String now = cur == null ? null : cur.title;
        String nextText = formatNext(next, nowStamp);
        ((TextView) findViewById(R.id.playerNow)).setText(now == null ? "" : now);
        ((TextView) findViewById(R.id.playerNext)).setText(nextText == null ? "" : nextText);
        showBottomBar = now != null || nextText != null;
        if (barsHidden) {
            bottomBar.setVisibility(View.INVISIBLE);
        } else if (showBottomBar) {
            if (bottomBar.getVisibility() != View.VISIBLE) bottomBar.setVisibility(View.VISIBLE);
            bottomBar.setAlpha(1f);
        } else {
            bottomBar.setVisibility(View.GONE);
        }
        if (isRadio) updateRadioBottomInset();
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

    private String nowStamp() {
        return new SimpleDateFormat("yyyyMMddHHmm", Locale.ROOT).format(new Date());
    }

    /** 下一档节目；当天显示 "HH:mm 标题"，跨天加日期。 */
    private static String formatNext(Program next, String now) {
        if (next == null || next.start == null || next.start.length() < 12) return null;
        String s = next.start.substring(0, 12);
        String hm = s.substring(8, 10) + ":" + s.substring(10, 12);
        String day = s.substring(4, 8);
        String today = now.substring(4, 8);
        String prefix = day.equals(today)
                ? hm
                : s.substring(4, 6) + "-" + s.substring(6, 8) + " " + hm;
        return prefix + " " + next.title;
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        isFullscreen = newConfig.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        ((TextView) findViewById(R.id.fullscreenBtn)).setText(isFullscreen ? "退出全屏" : "全屏");
        if (isRadio) {
            positionRadioText();
            updateRadioBottomInset();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityResumed = true;
        radioResumed = true;
        if (repo != null) {
            repo.ensurePrograms(false);
            guide = repo.guide();
            updateNowNext();
        }
        if (isRadio && radioReconnecting && !radioReconnectPending) scheduleRadioReconnect();
        if (pendingRetryOnResume) {
            pendingRetryOnResume = false;
            if (!sources.isEmpty()) scheduleRetry(200);
        }
        if (pendingPlayOnResume) {
            pendingPlayOnResume = false;
            playCurrent();
        } else if (resumeOnResume && player != null) {
            resumeOnResume = false;
            player.play();
        }
        handler.removeCallbacks(refreshPrograms);
        handler.postDelayed(refreshPrograms, NOW_REFRESH_MS);
        if (isRadio) {
            handler.removeCallbacks(radioWatchdog);
            handler.postDelayed(radioWatchdog, 3000);
        } else if (!barsHidden) {
            handler.removeCallbacks(hideBar);
            handler.postDelayed(hideBar, 5000);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        activityResumed = false;
        radioResumed = false;
        resumeOnResume = player != null && player.isPlaying();
        cancelPendingRetry();
        handler.removeCallbacks(refreshPrograms);
        handler.removeCallbacks(hideBar);
        if (isRadio) {
            handler.removeCallbacks(radioWatchdog);
            handler.removeCallbacks(radioReconnectTask);
            radioReconnectPending = false;
        }
        if (player != null) player.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        playSeq++;
        pendingRetryOnResume = false;
        radioReconnectPending = false;
        if (repo != null) repo.removeObserver(contentObserver);
        handler.removeCallbacksAndMessages(null);
        if (player != null) {
            player.removeListener(playerListener);
            player.release();
            player = null;
        }
    }
}
