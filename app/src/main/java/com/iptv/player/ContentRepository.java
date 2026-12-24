package com.iptv.player;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 订阅/EPG 的进程内共享仓库：
 * - 所有 Activity 共用同一份已解析数据，后台刷新完成后打开中的节目单/播放页也会更新；
 * - 下载和解析都放在后台线程；
 * - 按 URL 分缓存并持久化最后刷新时间，旋转/重建不重置 5 分钟节流，也不会重复请求；
 * - 订阅/EPG 地址清空时同步清空内存数据。
 */
public final class ContentRepository {

    public interface Observer {
        void onContentChanged();
    }

    private static final long AUTO_REFRESH_MS = 5 * 60 * 1000L;
    private static final String META_PREF = "iptv_content_meta";
    private static volatile ContentRepository sInstance;

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "iptv-content");
        t.setDaemon(true);
        return t;
    });
    private final Set<Observer> observers =
            Collections.newSetFromMap(new ConcurrentHashMap<Observer, Boolean>());
    private final Set<String> inFlight =
            Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private final SharedPreferences meta;

    private volatile List<Channel> channels = Collections.emptyList();
    private volatile EpgGuide guide = EpgGuide.EMPTY;

    private String channelsUrl = null;
    private String epgUrl = null;
    private String loadedChannelsCache = null;
    private String loadedEpgCache = null;
    private long channelsGen = 0;
    private long epgGen = 0;
    private long channelsNetVersion = 0;
    private long epgNetVersion = 0;
    private boolean channelsCacheLoading = false;
    private boolean epgCacheLoading = false;
    private boolean channelsLoading = false;
    private boolean epgLoading = false;
    private String channelsError = null;
    private String epgError = null;

    private ContentRepository(Context app) {
        this.app = app;
        this.meta = app.getSharedPreferences(META_PREF, Context.MODE_PRIVATE);
    }

    public static ContentRepository get(Context c) {
        if (sInstance == null) {
            synchronized (ContentRepository.class) {
                if (sInstance == null) sInstance = new ContentRepository(c.getApplicationContext());
            }
        }
        return sInstance;
    }

    public void addObserver(Observer o) {
        if (o != null) observers.add(o);
    }

    public void removeObserver(Observer o) {
        if (o != null) observers.remove(o);
    }

    public List<Channel> channels() { return channels; }

    public EpgGuide guide() { return guide; }

    public boolean channelsLoading() { return channelsLoading; }

    public String channelsError() { return channelsError; }

    public boolean epgLoading() { return epgLoading; }

    public String epgError() { return epgError; }

    private void notifyObservers() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(this::notifyObservers);
            return;
        }
        for (Observer o : observers) o.onContentChanged();
    }

    /** 设置页保存后调用：使在途请求失效、清缓存并清空内存状态。 */
    public void invalidate() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(this::invalidate);
            return;
        }
        Loader.invalidateAll(app);
        channelsGen++;
        epgGen++;
        channelsNetVersion++;
        epgNetVersion++;
        channelsUrl = null;
        epgUrl = null;
        loadedChannelsCache = null;
        loadedEpgCache = null;
        channels = Collections.emptyList();
        guide = EpgGuide.EMPTY;
        channelsError = null;
        epgError = null;
        channelsLoading = false;
        epgLoading = false;
        channelsCacheLoading = false;
        epgCacheLoading = false;
        notifyObservers();
    }

    public void ensureChannels(boolean force) {
        final String raw = Store.m3u(app);
        final String url = raw == null ? "" : raw.trim();
        if (url.isEmpty()) {
            if (!channels.isEmpty() || (channelsUrl != null && !channelsUrl.isEmpty())
                    || channelsError != null || channelsLoading || channelsCacheLoading) {
                channelsGen++;
                channelsNetVersion++;
                channelsUrl = "";
                loadedChannelsCache = null;
                channels = Collections.emptyList();
                channelsError = null;
                channelsLoading = false;
                channelsCacheLoading = false;
                notifyObservers();
            }
            return;
        }

        boolean changed = !url.equals(channelsUrl);
        if (changed) {
            channelsGen++;
            channelsNetVersion++;
            channelsUrl = url;
            loadedChannelsCache = null;
            channels = Collections.emptyList();
            channelsError = null;
            channelsLoading = false;
            channelsCacheLoading = false;
            notifyObservers();
        }

        final long gen = channelsGen;
        final long netVersion = channelsNetVersion;
        final String cacheName = Loader.channelsCacheName(url);
        final boolean hasCache = Loader.hasCache(app, cacheName);

        if (hasCache && !cacheName.equals(loadedChannelsCache) && !channelsCacheLoading) {
            channelsCacheLoading = true;
            io.execute(() -> {
                String text = Loader.readCacheString(app, cacheName);
                List<Channel> parsed = M3uParser.parse(text);
                main.post(() -> {
                    if (gen != channelsGen) return;
                    channelsCacheLoading = false;
                    if (netVersion != channelsNetVersion) return;
                    if (!parsed.isEmpty()) {
                        channels = parsed;
                        loadedChannelsCache = cacheName;
                        channelsError = null;
                    }
                    notifyObservers();
                });
            });
        }

        boolean due = force || !hasCache || isDue(cacheName);
        final String requestKey = cacheName + "@" + gen;
        if (due && !inFlight.contains(requestKey)) {
            inFlight.add(requestKey);
            markFetch(cacheName);
            channelsLoading = true;
            channelsError = null;
            notifyObservers();
            Loader.refresh(app, url, cacheName, new Loader.RefreshCallback() {
                @Override public void changed(String content) {
                    io.execute(() -> {
                        List<Channel> parsed = M3uParser.parse(content);
                        main.post(() -> {
                            inFlight.remove(requestKey);
                            if (gen != channelsGen) return;
                            if (!url.equals(currentM3uUrl())) return;
                            channelsLoading = false;
                            if (!parsed.isEmpty()) {
                                channels = parsed;
                                loadedChannelsCache = cacheName;
                                channelsError = null;
                                channelsNetVersion++;
                            } else {
                                channelsError = "没有可用频道";
                            }
                            notifyObservers();
                        });
                    });
                }

                @Override public void notModified() {
                    inFlight.remove(requestKey);
                    if (gen != channelsGen) return;
                    if (!url.equals(currentM3uUrl())) return;
                    channelsLoading = false;
                    channelsError = null;
                    notifyObservers();
                }

                @Override public void failed(String reason) {
                    inFlight.remove(requestKey);
                    if (gen != channelsGen) return;
                    if (!url.equals(currentM3uUrl())) return;
                    channelsLoading = false;
                    channelsError = reason == null ? "网络错误" : reason;
                    notifyObservers();
                }
            });
        }
    }

    public void ensurePrograms(boolean force) {
        final String raw = Store.epg(app);
        final String url = raw == null ? "" : raw.trim();
        if (url.isEmpty()) {
            if (!guide.programs.isEmpty() || (epgUrl != null && !epgUrl.isEmpty())
                    || epgError != null || epgLoading || epgCacheLoading) {
                epgGen++;
                epgNetVersion++;
                epgUrl = "";
                loadedEpgCache = null;
                guide = EpgGuide.EMPTY;
                epgError = null;
                epgLoading = false;
                epgCacheLoading = false;
                notifyObservers();
            }
            return;
        }

        boolean changed = !url.equals(epgUrl);
        if (changed) {
            epgGen++;
            epgNetVersion++;
            epgUrl = url;
            loadedEpgCache = null;
            guide = EpgGuide.EMPTY;
            epgError = null;
            epgLoading = false;
            epgCacheLoading = false;
            notifyObservers();
        }

        final long gen = epgGen;
        final long netVersion = epgNetVersion;
        final String cacheName = Loader.epgCacheName(url);
        final boolean hasCache = Loader.hasCache(app, cacheName);

        if (hasCache && !cacheName.equals(loadedEpgCache) && !epgCacheLoading) {
            epgCacheLoading = true;
            io.execute(() -> {
                String text = Loader.readCacheString(app, cacheName);
                EpgGuide parsed = EpgParser.parseGuide(text);
                main.post(() -> {
                    if (gen != epgGen) return;
                    epgCacheLoading = false;
                    if (netVersion != epgNetVersion) return;
                    if (!parsed.programs.isEmpty()) {
                        guide = parsed;
                        loadedEpgCache = cacheName;
                        epgError = null;
                    }
                    notifyObservers();
                });
            });
        }

        boolean due = force || !hasCache || isDue(cacheName);
        final String requestKey = cacheName + "@" + gen;
        if (due && !inFlight.contains(requestKey)) {
            inFlight.add(requestKey);
            markFetch(cacheName);
            epgLoading = true;
            epgError = null;
            notifyObservers();
            Loader.refresh(app, url, cacheName, new Loader.RefreshCallback() {
                @Override public void changed(String content) {
                    io.execute(() -> {
                        EpgGuide parsed = EpgParser.parseGuide(content);
                        main.post(() -> {
                            inFlight.remove(requestKey);
                            if (gen != epgGen) return;
                            if (!url.equals(currentEpgUrl())) return;
                            epgLoading = false;
                            if (!parsed.programs.isEmpty()) {
                                guide = parsed;
                                loadedEpgCache = cacheName;
                                epgError = null;
                                epgNetVersion++;
                            } else {
                                epgError = "没有可用节目单";
                            }
                            notifyObservers();
                        });
                    });
                }

                @Override public void notModified() {
                    inFlight.remove(requestKey);
                    if (gen != epgGen) return;
                    if (!url.equals(currentEpgUrl())) return;
                    epgLoading = false;
                    epgError = null;
                    notifyObservers();
                }

                @Override public void failed(String reason) {
                    inFlight.remove(requestKey);
                    if (gen != epgGen) return;
                    if (!url.equals(currentEpgUrl())) return;
                    epgLoading = false;
                    epgError = reason == null ? "网络错误" : reason;
                    notifyObservers();
                }
            });
        }
    }

    private String currentM3uUrl() {
        String u = Store.m3u(app);
        return u == null ? "" : u.trim();
    }

    private String currentEpgUrl() {
        String u = Store.epg(app);
        return u == null ? "" : u.trim();
    }

    private boolean isDue(String cacheName) {
        long last = meta.getLong("last_" + cacheName, 0L);
        if (last <= 0) return true;
        long delta = System.currentTimeMillis() - last;
        return delta < 0 || delta >= AUTO_REFRESH_MS;
    }

    private void markFetch(String cacheName) {
        meta.edit().putLong("last_" + cacheName, System.currentTimeMillis()).apply();
    }
}
