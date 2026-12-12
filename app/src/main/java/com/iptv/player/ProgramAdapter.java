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
    /** 长按节目：触屏长按 / 遥控器长按 OK，用于生成 AI 摘要。 */
    public interface OnLongPress { void onLongPress(Program p); }

    private List<Program> data;
    private Channel channel;
    /** 当前正在播出的节目下标；-1 表示没有（非今天，或节目单里没有）。 */
    private int nowPos = -1;
    private final OnPlay cb;
    private final OnLongPress longCb;

    public ProgramAdapter(List<Program> data, OnPlay cb, OnLongPress longCb) {
        this.data = data;
        this.cb = cb;
        this.longCb = longCb;
    }

    public void setData(List<Program> data, Channel ch) {
        this.data = data;
        this.channel = ch;
        notifyDataSetChanged();
    }

    /** 设置“正在播出”的下标，并刷新高亮。 */
    public void setNowPos(int pos) {
        this.nowPos = pos;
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
        boolean isNow = pos == nowPos;
        // 日期：XMLTV start = 20261130193000 +0800
        String d = p.start.length() >= 8 ? p.start.substring(4, 6) + "-" + p.start.substring(6, 8) : "";
        if (isNow) {
            h.date.setText("正在播出");
            h.date.setTextColor(0xFF7FB2FF);
        } else {
            h.date.setText(d);
            h.date.setTextColor(0xFF9AA4B2);
        }
        h.time.setText(EpgParser.fmtTime(p.start) + "-" + EpgParser.fmtTime(p.end));
        h.title.setText(p.title);
        h.desc.setText(p.desc);
        h.itemView.setBackgroundResource(isNow ? R.drawable.item_now : R.drawable.item_bg);
        h.itemView.setOnClickListener(v -> { if (channel != null) cb.onPlay(channel); });
        h.itemView.setOnLongClickListener(v -> {
            if (longCb == null) return false;
            longCb.onLongPress(p);
            return true;
        });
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
