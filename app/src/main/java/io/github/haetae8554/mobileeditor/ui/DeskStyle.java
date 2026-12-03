package io.github.haetae8554.mobileeditor.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

final class DeskStyle {
    static final int PAPER=0xfff7f6f0, INK=0xff202e2a, MUTED=0xff53645d, GREEN=0xff275c4e,
        SOFT=0xffe6eee7, WHITE=0xfffffefa, LINE=0xffcfdbd2;
    final Context context;
    DeskStyle(Context context) { this.context=context; }
    int dp(float n) { return Math.round(n*context.getResources().getDisplayMetrics().density); }
    GradientDrawable surface(int color,int radius) {
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    TextView text(String value,int size,int color) {
        TextView t=new TextView(context); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        t.setIncludeFontPadding(true); return t;
    }
    TextView heading(String value,int size) {
        TextView t=text(value,size,INK); t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL)); return t;
    }
    Button button(String label,boolean primary,Runnable action) {
        Button b=new Button(context); b.setText(label); b.setAllCaps(false); b.setTextSize(15);
        b.setTextColor(primary?WHITE:GREEN); b.setMinWidth(0); b.setMinimumWidth(0);
        b.setMinHeight(dp(48)); b.setMinimumHeight(dp(48)); b.setPadding(dp(12),dp(6),dp(12),dp(6));
        b.setStateListAnimator(null); b.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x30275c4e),surface(primary?GREEN:SOFT,13),null));
        b.setOnClickListener(v->action.run()); return b;
    }
    LinearLayout column() { LinearLayout l=new LinearLayout(context); l.setOrientation(LinearLayout.VERTICAL); return l; }
    LinearLayout row() { LinearLayout l=new LinearLayout(context); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    void pad(View v,int x,int y) { v.setPadding(dp(x),dp(y),dp(x),dp(y)); }
    void gap(LinearLayout l,int size) {
        boolean horizontal=l.getOrientation()==LinearLayout.HORIZONTAL;
        l.addView(new Space(context),horizontal?dp(size):1,horizontal?1:dp(size));
    }
    void weighted(LinearLayout row,View view) { row.addView(view,new LinearLayout.LayoutParams(0,-2,1)); }
}
