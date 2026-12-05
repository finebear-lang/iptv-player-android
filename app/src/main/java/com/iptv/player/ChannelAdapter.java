package com.iptv.player;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ChannelAdapter extends RecyclerView.Adapter<ChannelAdapter.VH> {
    public interface OnSelect { void onSelect(Channel channel); }

    private List<Channel> data;
    private List<Program> programs;
    private final OnSelect cb;
    private Map<String, String> nowMap = new HashMap<>();
    private long now = System.currentTimeMillis();

    public ChannelAdapter(List<Channel> data, List<Program> programs, OnSelect cb) {
        this.data = data == null ? new ArrayList<>() : data;
        this.programs = programs == null ? new ArrayList<>() : programs;
        this.cb = cb;
        buildNow();
    }

    public void setData(List<Channel> data, List<Program> programs) {
        this.data = data;
        if (programs != null) this.programs = programs;
        buildNow();
        notifyDataSetChanged();
    }

    public void setPrograms(List<Program> programs) {
        this.programs = programs;
        buildNow();
        notifyDataSetChanged();
    }

    private void buildNow() {
        nowMap.clear();
        // XMLTV 时间为本地时间字符串，取当前时刻近似匹配
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("HHmm", java.util.Locale.getDefault());
        String cur = sdf.format(new java.util.Date(now));
        int curMin = Integer.parseInt(cur.substring(0, 2)) * 60 + Integer.parseInt(cur.substring(2));
        for (Program p : programs) {
            String s = EpgParser.fmtTime(p.start).replace(":", "");
            String e = EpgParser.fmtTime(p.end).replace(":", "");
            if (s.isEmpty() || e.isEmpty()) continue;
            int sm = Integer.parseInt(s.substring(0, 2)) * 60 + Integer.parseInt(s.substring(2));
            int em = Integer.parseInt(e.substring(0, 2)) * 60 + Integer.parseInt(e.substring(2));
            if (curMin >= sm && curMin < em && !nowMap.containsKey(p.channelId)) {
                nowMap.put(p.channelId, p.title);
            }
        }
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_channel, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        Channel c = data.get(pos);
        h.name.setText(c.name);
        String n = nowMap.get(c.id);
        h.now.setText(n == null ? "" : n);
        h.itemView.setOnClickListener(v -> cb.onSelect(c));
    }

    @Override
    public int getItemCount() { return data.size(); }

    static class VH extends RecyclerView.ViewHolder {
        TextView name, now;
        VH(View v) {
            super(v);
            name = v.findViewById(R.id.channelName);
            now = v.findViewById(R.id.channelNow);
        }
    }
}
