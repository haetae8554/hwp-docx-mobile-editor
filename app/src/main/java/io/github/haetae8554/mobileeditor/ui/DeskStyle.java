package io.github.haetae8554.mobileeditor.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import io.github.haetae8554.mobileeditor.R;

final class DeskStyle {
    final int canvas, page, ink, mutedInk;
    private final int accent, accentSurface;
    final Context context;
    DeskStyle(Context context) {
        this.context=context;
        canvas=context.getColor(R.color.canvas);
        page=context.getColor(R.color.page);
        ink=context.getColor(R.color.ink);
        mutedInk=context.getColor(R.color.muted_ink);
        accent=context.getColor(R.color.accent);
        accentSurface=context.getColor(R.color.accent_surface);
    }
    int dp(float n) { return Math.round(n*context.getResources().getDisplayMetrics().density); }
    GradientDrawable surface(int color,int radius) {
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    TextView text(String value,int size,int color) {
        TextView t=new TextView(context); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        t.setIncludeFontPadding(true); return t;
    }
    TextView heading(String value,int size) {
        TextView t=text(value,size,ink); t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL)); return t;
    }
    Button button(String label,boolean primary,Runnable action) {
        Button b=new Button(context); b.setText(label); b.setAllCaps(false); b.setTextSize(15);
        b.setTextColor(primary?page:accent); b.setMinWidth(0); b.setMinimumWidth(0);
        b.setMinHeight(dp(48)); b.setMinimumHeight(dp(48)); b.setPadding(dp(12),dp(6),dp(12),dp(6));
        b.setStateListAnimator(null); b.setBackground(new android.graphics.drawable.RippleDrawable(
            context.getColorStateList(primary?R.color.light_ripple:R.color.accent_ripple),
            surface(primary?accent:accentSurface,13),null));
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
