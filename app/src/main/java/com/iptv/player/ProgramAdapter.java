package com.iptv.player;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class ProgramAdapter extends RecyclerView.Adapter<ProgramAdapter.VH> {
    public interface OnPlay { void onPlay(Channel ch); }

    private List<Program> data;
    private Channel channel;
    private final OnPlay cb;

    public ProgramAdapter(List<Program> data, OnPlay cb) {
        this.data = data;
        this.cb = cb;
    }

    public void setData(List<Program> data, Channel ch) {
        this.data = data;
        this.channel = ch;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_program, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        Program p = data.get(pos);
        // 日期：XMLTV start = 20261130193000 +0800
        String d = p.start.length() >= 8 ? p.start.substring(4, 6) + "-" + p.start.substring(6, 8) : "";
        h.date.setText(d);
        h.time.setText(EpgParser.fmtTime(p.start) + "-" + EpgParser.fmtTime(p.end));
        h.title.setText(p.title);
        h.desc.setText(p.desc);
        h.itemView.setOnClickListener(v -> { if (channel != null) cb.onPlay(channel); });
    }

    @Override
    public int getItemCount() { return data.size(); }

    static class VH extends RecyclerView.ViewHolder {
        TextView date, time, title, desc;
        VH(View v) {
            super(v);
            date = v.findViewById(R.id.progDate);
            time = v.findViewById(R.id.progTime);
            title = v.findViewById(R.id.progTitle);
            desc = v.findViewById(R.id.progDesc);
        }
    }
}
