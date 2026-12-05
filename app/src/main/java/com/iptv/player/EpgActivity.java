package com.iptv.player;

import android.content.Intent;
import android.os.Bundle;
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

    private List<Channel> allChannels = new ArrayList<>();
    private List<Program> programs = new ArrayList<>();
    private List<String> groups = new ArrayList<>();
    private String currentGroup;
    private Channel currentChannel;

    private EpgChannelAdapter channelAdapter;
    private ProgramAdapter programAdapter;
    private Calendar selectedDate = Calendar.getInstance();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_epg);

        findViewById(R.id.epgBackBtn).setOnClickListener(v -> finish());

        // 日期切换
        findViewById(R.id.prevDayBtn).setOnClickListener(v -> {
            selectedDate.add(Calendar.DAY_OF_MONTH, -1);
            updateDateLabel();
            if (currentChannel != null) showPrograms(currentChannel);
        });
        findViewById(R.id.nextDayBtn).setOnClickListener(v -> {
            selectedDate.add(Calendar.DAY_OF_MONTH, 1);
            updateDateLabel();
            if (currentChannel != null) showPrograms(currentChannel);
        });
        findViewById(R.id.dateBtn).setOnClickListener(v -> {
            new android.app.DatePickerDialog(this,
                (view, year, month, dayOfMonth) -> {
                    selectedDate.set(year, month, dayOfMonth);
                    updateDateLabel();
                    if (currentChannel != null) showPrograms(currentChannel);
                },
                selectedDate.get(Calendar.YEAR),
                selectedDate.get(Calendar.MONTH),
                selectedDate.get(Calendar.DAY_OF_MONTH)).show();
        });
        updateDateLabel();

        allChannels = M3uParser.parse(Loader.readCacheString(this, "channels.m3u"));
        programs = EpgParser.parse(Loader.readCacheString(this, "epg.xml"));

        // 第一级：分组
        Map<String, Boolean> gm = new LinkedHashMap<>();
        for (Channel c : allChannels) gm.put(c.group, true);
        groups = new ArrayList<>(gm.keySet());

        boolean portrait = getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_PORTRAIT;
        RecyclerView groupList = findViewById(R.id.epgGroupList);
        groupList.setLayoutManager(new LinearLayoutManager(this,
                portrait ? LinearLayoutManager.HORIZONTAL : LinearLayoutManager.VERTICAL, false));
        GroupAdapter groupAdapter = new GroupAdapter(groups, g -> {
            currentGroup = g;
            applyChannels("");
        });
        groupList.setAdapter(groupAdapter);

        // 第二级：频道
        RecyclerView chList = findViewById(R.id.epgChannelList);
        chList.setLayoutManager(new LinearLayoutManager(this,
                portrait ? LinearLayoutManager.HORIZONTAL : LinearLayoutManager.VERTICAL, false));
        channelAdapter = new EpgChannelAdapter(new ArrayList<>(), ch -> {
            currentChannel = ch;
            showPrograms(ch);
        });
        chList.setAdapter(channelAdapter);

        // 第三级：节目
        RecyclerView progList = findViewById(R.id.programList);
        progList.setLayoutManager(new LinearLayoutManager(this));
        programAdapter = new ProgramAdapter(new ArrayList<>(), ch -> {
            Intent i = new Intent(this, PlayerActivity.class);
            i.putExtra("name", ch.name);
            i.putExtra("url", ch.url);
            i.putExtra("id", ch.id);
            startActivity(i);
        });
        progList.setAdapter(programAdapter);

        // 搜索框：在当前分组内过滤
        EditText search = findViewById(R.id.epgSearch);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                applyChannels(s.toString().trim().toLowerCase());
            }
        });

        if (!groups.isEmpty()) {
            currentGroup = groups.get(0);
            applyChannels("");
        }
    }

    private void applyChannels(String q) {
        List<Channel> filtered = new ArrayList<>();
        for (Channel c : allChannels) {
            if (currentGroup != null && !currentGroup.equals(c.group)) continue;
            if (q.isEmpty() || c.name.toLowerCase().contains(q)) filtered.add(c);
        }
        channelAdapter.setData(filtered);
        // 自动选第一个显示节目
        if (!filtered.isEmpty()) {
            currentChannel = filtered.get(0);
            showPrograms(currentChannel);
        } else {
            ((TextView) findViewById(R.id.epgTitle)).setText("无匹配频道");
            ((TextView) findViewById(R.id.epgHint)).setText("");
            programAdapter.setData(new ArrayList<>(), null);
        }
    }

    private void updateDateLabel() {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault());
        ((android.widget.TextView) findViewById(R.id.dateBtn)).setText(f.format(selectedDate.getTime()));
    }

    private void showPrograms(Channel ch) {
        ((TextView) findViewById(R.id.epgTitle)).setText(ch.name);
        List<Program> forCh = new ArrayList<>();
        java.text.SimpleDateFormat day = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault());
        String dayStr = day.format(selectedDate.getTime());
        for (Program p : programs) {
            if (p.channelId.equals(ch.id) && p.start.startsWith(dayStr)) forCh.add(p);
        }
        forCh.sort((a, b) -> a.start.compareTo(b.start));
        java.text.SimpleDateFormat mdFmt = new java.text.SimpleDateFormat("MM月dd日", java.util.Locale.getDefault());
        String md = mdFmt.format(selectedDate.getTime());
        String label = dayStr.equals(day.format(java.util.Calendar.getInstance().getTime())) ? "今天" : md;
        ((TextView) findViewById(R.id.epgHint)).setText(label + " " + forCh.size() + " 个节目 · 点节目可直接观看");
        programAdapter.setData(forCh, ch);
    }
}
