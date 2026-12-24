package com.iptv.player;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class EpgActivity extends AppCompatActivity {

    private static final long NOW_TICK_MS = 30 * 1000L;

    private final List<Channel> allChannels = new ArrayList<>();
    private final List<String> groups = new ArrayList<>();
    private EpgGuide guide = EpgGuide.EMPTY;
    private String currentGroup;
    private Channel currentChannel;

    private GroupAdapter groupAdapter;
    private EpgChannelAdapter channelAdapter;
    private ProgramAdapter programAdapter;
    private RecyclerView progList;
    private Calendar selectedDate = Calendar.getInstance();
    private ContentRepository repo;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final ContentRepository.Observer contentObserver = this::refreshFromRepo;
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (currentChannel != null) showPrograms(currentChannel, false);
            handler.postDelayed(this, NOW_TICK_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_epg);

        findViewById(R.id.epgBackBtn).setOnClickListener(v -> finish());

        // 日期切换
        findViewById(R.id.prevDayBtn).setOnClickListener(v -> {
            selectedDate.add(Calendar.DAY_OF_MONTH, -1);
            updateDateLabel();
            if (currentChannel != null) showPrograms(currentChannel, true);
        });
        findViewById(R.id.nextDayBtn).setOnClickListener(v -> {
            selectedDate.add(Calendar.DAY_OF_MONTH, 1);
            updateDateLabel();
            if (currentChannel != null) showPrograms(currentChannel, true);
        });
        findViewById(R.id.dateBtn).setOnClickListener(v -> {
            new android.app.DatePickerDialog(this,
                (view, year, month, dayOfMonth) -> {
                    selectedDate.set(year, month, dayOfMonth);
                    updateDateLabel();
                    if (currentChannel != null) showPrograms(currentChannel, true);
                },
                selectedDate.get(Calendar.YEAR),
                selectedDate.get(Calendar.MONTH),
                selectedDate.get(Calendar.DAY_OF_MONTH)).show();
        });
        updateDateLabel();

        boolean portrait = getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_PORTRAIT;
        RecyclerView groupList = findViewById(R.id.epgGroupList);
        groupList.setLayoutManager(new LinearLayoutManager(this,
                portrait ? LinearLayoutManager.HORIZONTAL : LinearLayoutManager.VERTICAL, false));
        groupAdapter = new GroupAdapter(groups, g -> {
            currentGroup = g;
            applyChannels(currentQuery(), true);
        });
        groupList.setAdapter(groupAdapter);

        // 第二级：频道
        RecyclerView chList = findViewById(R.id.epgChannelList);
        chList.setLayoutManager(new LinearLayoutManager(this,
                portrait ? LinearLayoutManager.HORIZONTAL : LinearLayoutManager.VERTICAL, false));
        channelAdapter = new EpgChannelAdapter(new ArrayList<>(), ch -> {
            currentChannel = ch;
            showPrograms(ch, true);
        });
        chList.setAdapter(channelAdapter);

        // 第三级：节目
        progList = findViewById(R.id.programList);
        progList.setLayoutManager(new LinearLayoutManager(this));
        programAdapter = new ProgramAdapter(new ArrayList<>(), ch -> {
            Intent i = new Intent(this, PlayerActivity.class);
            i.putExtra("name", ch.name);
            i.putExtra("url", ch.url);
            i.putExtra("sources", new java.util.ArrayList<>(ch.sources));
            i.putExtra("id", ch.id);
            i.putExtra("radio", ch.radio);
            startActivity(i);
        }, this::askSummary);
        progList.setAdapter(programAdapter);

        // 搜索框：在当前分组内过滤
        EditText search = findViewById(R.id.epgSearch);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                applyChannels(s.toString().trim().toLowerCase(), true);
            }
        });

        repo = ContentRepository.get(this);
        repo.addObserver(contentObserver);
    }

    @Override
    protected void onResume() {
        super.onResume();
        repo.ensureChannels(false);
        repo.ensurePrograms(false);
        refreshFromRepo();
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, NOW_TICK_MS);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        repo.removeObserver(contentObserver);
        handler.removeCallbacksAndMessages(null);
    }

    private void refreshFromRepo() {
        List<Channel> latest = repo.channels();
        allChannels.clear();
        allChannels.addAll(latest);
        guide = repo.guide();

        Map<String, Boolean> gm = new LinkedHashMap<>();
        for (Channel c : allChannels) gm.put(c.group, true);
        groups.clear();
        groups.addAll(gm.keySet());
        if (currentGroup == null || !groups.contains(currentGroup)) {
            currentGroup = groups.isEmpty() ? null : groups.get(0);
        }
        groupAdapter.setData(new ArrayList<>(groups));
        boolean firstBind = currentChannel == null;
        applyChannels(currentQuery(), firstBind);
    }

    private String currentQuery() {
        return ((EditText) findViewById(R.id.epgSearch)).getText().toString().trim().toLowerCase();
    }

    private void applyChannels(String q, boolean scrollToNow) {
        boolean searching = !q.isEmpty();
        List<Channel> filtered = new ArrayList<>();
        for (Channel c : allChannels) {
            if (!searching && currentGroup != null && !currentGroup.equals(c.group)) continue;
            if (searching) {
                if (c.name.toLowerCase().contains(q) || c.group.toLowerCase().contains(q)) filtered.add(c);
            } else {
                filtered.add(c);
            }
        }
        channelAdapter.setData(filtered, searching);
        if (filtered.isEmpty()) {
            // 过滤结果为空时必须清掉旧频道，否则点日期按钮会切回旧频道的节目
            currentChannel = null;
            ((TextView) findViewById(R.id.epgTitle)).setText("无匹配频道");
            ((TextView) findViewById(R.id.epgHint)).setText("");
            programAdapter.setData(new ArrayList<>(), null);
            programAdapter.setNowPos(-1);
            setDateButtonsEnabled(false);
            return;
        }
        Channel selected = null;
        if (currentChannel != null) {
            for (Channel c : filtered) {
                if (sameChannel(c, currentChannel)) {
                    selected = c;
                    break;
                }
            }
        }
        if (selected == null) selected = filtered.get(0);
        currentChannel = selected;
        setDateButtonsEnabled(true);
        showPrograms(currentChannel, scrollToNow);
    }

    private static boolean sameChannel(Channel a, Channel b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        if (!a.id.isEmpty() || !b.id.isEmpty()) {
            return a.id.equals(b.id) && a.name.equals(b.name);
        }
        return a.name.equals(b.name) && a.group.equals(b.group);
    }

    private void setDateButtonsEnabled(boolean enabled) {
        int[] ids = {R.id.prevDayBtn, R.id.nextDayBtn, R.id.dateBtn};
        for (int id : ids) {
            TextView v = findViewById(id);
            if (v != null) {
                v.setEnabled(enabled);
                v.setAlpha(enabled ? 1f : 0.4f);
            }
        }
    }

    private void updateDateLabel() {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault());
        ((android.widget.TextView) findViewById(R.id.dateBtn)).setText(f.format(selectedDate.getTime()));
    }

    private void showPrograms(Channel ch, boolean scrollToNow) {
        ((TextView) findViewById(R.id.epgTitle)).setText(ch.name);
        java.text.SimpleDateFormat day = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault());
        String dayStr = day.format(selectedDate.getTime());
        List<Program> forCh = guide.programsFor(ch, dayStr);
        java.text.SimpleDateFormat mdFmt = new java.text.SimpleDateFormat("MM月dd日", java.util.Locale.getDefault());
        String md = mdFmt.format(selectedDate.getTime());
        boolean isToday = dayStr.equals(day.format(java.util.Calendar.getInstance().getTime()));
        String label = isToday ? "今天" : md;
        ((TextView) findViewById(R.id.epgHint)).setText(label + " " + forCh.size() + " 个节目 · 点节目可直接观看 · 长按出 AI 摘要");

        int nowIdx = -1;
        if (isToday) {
            String nowStamp = new java.text.SimpleDateFormat("yyyyMMddHHmm", java.util.Locale.getDefault())
                    .format(new java.util.Date());
            nowIdx = EpgParser.indexOfNow(forCh, nowStamp);
        }
        programAdapter.setData(forCh, ch);
        programAdapter.setNowPos(nowIdx);
        if (scrollToNow && nowIdx > 0 && progList != null) {
            RecyclerView.LayoutManager lm = progList.getLayoutManager();
            if (lm instanceof LinearLayoutManager) {
                ((LinearLayoutManager) lm).scrollToPositionWithOffset(nowIdx, 0);
            }
        }
    }

    /** 长按节目：用 Grok 生成一句话摘要。 */
    private void askSummary(final Program p) {
        final String apiKey = Store.grokKey(this);
        if (apiKey.isEmpty()) {
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("未配置 Grok API Key")
                    .setMessage("节目单 AI 摘要需要 xAI 的 API Key，在「设置」里填入后可用。\n\n"
                            + "Key 只保存在本机（应用已关闭系统备份，不会随备份上云），请求只发往 api.x.ai。")
                    .setPositiveButton("去设置", (d, w) ->
                            startActivity(new Intent(this, SettingsActivity.class)))
                    .setNegativeButton("取消", null)
                    .show();
            return;
        }

        final String cacheKey = p.channelId + "|" + p.start;
        String cached = Store.summary(this, cacheKey);
        if (!cached.isEmpty()) {
            showTextDialog(p.title, cached);
            return;
        }

        final Context appCtx = getApplicationContext();
        final androidx.appcompat.app.AlertDialog dlg =
                new androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle(p.title)
                        .setMessage("正在让 Grok 生成摘要…")
                        .setNegativeButton("关闭", null)
                        .create();
        final boolean[] userClosed = {false};
        dlg.setOnDismissListener(d -> userClosed[0] = true);
        dlg.show();

        GrokClient.summarize(p, apiKey, (summary, error) -> {
            // 先落缓存，再管界面：旋转/退出导致 Activity 销毁时也不丢结果，下次不用重复计费
            if (summary != null && !summary.isEmpty()) {
                Store.saveSummary(appCtx, cacheKey, summary);
            }
            if (isFinishing() || isDestroyed()) return;
            if (userClosed[0]) return; // 用户主动关掉“正在生成”弹窗后不再弹新框
            if (summary != null && !summary.isEmpty()) {
                if (dlg.isShowing()) dlg.setMessage(summary);
                else showTextDialog(p.title, summary);
            } else if (GrokClient.ERROR_BUSY.equals(error)) {
                String msg = "这个节目正在生成中，稍等一下…";
                if (dlg.isShowing()) dlg.setMessage(msg);
                else showTextDialog(p.title, msg);
            } else {
                String msg = "生成失败：" + (error == null ? "未知错误" : error)
                        + "\n\n请检查设置里的 Key 是否正确，以及本机能否访问 api.x.ai。";
                if (dlg.isShowing()) dlg.setMessage(msg);
                else showTextDialog("生成失败", msg);
            }
        });
    }

    private void showTextDialog(String title, String msg) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton("关闭", null)
                .show();
    }
}
