package com.shuttermute.app;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * One UI 9 스타일 화면: 크게 펼쳐진 제목 영역이 스크롤하면 위쪽 툴바로 접히고,
 * 둥근 카드 목록과 화면 아래 떠 있는 알약 모양 버튼 바를 씁니다.
 */
public class MainActivity extends Activity {
    private int BG, CARD, LINE, TEXT, SUB, ACCENT, TONAL;
    private static final int GREEN = 0xFF2DB55D;
    private static final int RED = 0xFFF0453A;
    private static final int GRAY = 0xFF8E8E93;
    private static final int TOOLBAR_DP = 56;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView statusTitle, statusSub;
    private ImageView statusIcon;
    private View statusIconBg;
    private TextView primaryBtn;
    private volatile boolean busy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        BG = dark ? 0xFF000000 : 0xFFF4F4F4;
        CARD = dark ? 0xFF171717 : 0xFFFFFFFF;
        LINE = dark ? 0xFF2B2B2B : 0xFFE8E8E8;
        TEXT = dark ? 0xFFFAFAFA : 0xFF000000;
        SUB = dark ? 0xFF9E9E9E : 0xFF737373;
        ACCENT = dark ? 0xFF3E91FF : 0xFF0A6CFF;
        TONAL = dark ? 0xFF262626 : 0xFFEDEDED;
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        WindowInsetsController wic = getWindow().getInsetsController();
        if (wic != null) {
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            wic.setSystemBarsAppearance(dark ? 0 : light, light);
        }

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
        GuardJobService.schedule(this);
        refreshStatus();
    }

    private void build() {
        boolean paired = AdbHelper.isPaired(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), 0, dp(12), dp(120));

        // 펼쳐진 제목 영역 (화면 위쪽 약 3분의 1)
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int headerH = Math.max(dp(200), (int) (screenH * 0.3f));
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER);
        header.setPadding(dp(24), dp(TOOLBAR_DP), dp(24), dp(24));
        TextView bigTitle = text("카메라 무음", 32, TEXT, true);
        bigTitle.setGravity(Gravity.CENTER);
        header.addView(bigTitle);
        TextView bigSub = text(paired ? "갤럭시 카메라 셔터음" : "처음 한 번만 설정하면 돼요", 14, SUB, false);
        bigSub.setGravity(Gravity.CENTER);
        bigSub.setPadding(0, dp(6), 0, 0);
        header.addView(bigSub);
        root.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, headerH));

        root.addView(statusCard());

        if (paired) {
            root.addView(section("자동"));
            LinearLayout auto = card();
            auto.addView(switchRow());
            auto.addView(divider());
            boolean unrestricted = getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
            auto.addView(row("백그라운드 제한 해제",
                    unrestricted ? "허용됨" : "자동 보호가 잘 동작하도록 배터리 제한을 풀어주세요.",
                    unrestricted ? null : "설정", v -> requestUnrestricted()));
            auto.addView(divider());
            auto.addView(row("다시 페어링", "연결이 안 될 때만 사용하세요.", "시작", v -> startPairing()));
            root.addView(auto);
        } else {
            root.addView(section("처음 설정 (한 번만)"));
            boolean dev = AdbHelper.isDevOptionsOn(this);
            boolean wifi = AdbHelper.isOnWifi(this);
            LinearLayout steps = card();
            steps.addView(stepRow(1, dev, "개발자 옵션 켜기",
                    "휴대전화 정보 › 소프트웨어 정보 › ‘빌드번호’를 7번 탭"));
            steps.addView(divider());
            steps.addView(stepRow(2, wifi, "와이파이 연결", "무선 디버깅은 와이파이에서만 켜져요"));
            steps.addView(divider());
            steps.addView(stepRow(3, false, "페어링",
                    "‘무선 디버깅’ 켜기 (‘이 네트워크에서 항상 허용’ 체크) › ‘페어링 코드로 기기 페어링’ › 위에 뜨는 알림에 코드 입력"));
            root.addView(steps);
        }

        TextView notes = text("무음·진동 모드이거나 시스템 음량이 0일 때 셔터음이 나지 않아요.\n"
                + "타인을 몰래 촬영하는 행위는 불법입니다.", 13, SUB, false);
        notes.setLineSpacing(dp(3), 1f);
        notes.setPadding(dp(12), dp(24), dp(12), 0);
        root.addView(notes);

        SnapScrollView scroll = new SnapScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.addView(root);

        // 접힌 툴바: 스크롤하면 작은 제목이 나타남
        FrameLayout toolbar = new FrameLayout(this);
        TextView smallTitle = text("카메라 무음", 20, TEXT, true);
        smallTitle.setAlpha(0f);
        FrameLayout.LayoutParams stl = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL | Gravity.START);
        stl.leftMargin = dp(24);
        toolbar.addView(smallTitle, stl);
        if (paired) {
            ImageView refresh = new ImageView(this);
            refresh.setImageResource(R.drawable.ic_refresh);
            refresh.setImageTintList(ColorStateList.valueOf(TEXT));
            refresh.setScaleType(ImageView.ScaleType.CENTER);
            refresh.setBackground(new RippleDrawable(ColorStateList.valueOf(withAlpha(TEXT, 0x22)), null, null));
            refresh.setContentDescription("새로고침");
            refresh.setOnClickListener(v -> refreshStatus());
            FrameLayout.LayoutParams rl = new FrameLayout.LayoutParams(dp(48), dp(48),
                    Gravity.CENTER_VERTICAL | Gravity.END);
            rl.rightMargin = dp(8);
            toolbar.addView(refresh, rl);
        }

        int collapseAt = headerH - dp(TOOLBAR_DP);
        scroll.snapTarget = collapseAt;
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> {
            float p = Math.min(1f, y / (float) Math.max(1, collapseAt));
            bigTitle.setAlpha(Math.max(0f, 1f - p * 1.6f));
            bigSub.setAlpha(Math.max(0f, 1f - p * 2f));
            header.setTranslationY(y * 0.35f);
            float q = Math.max(0f, Math.min(1f, (y - collapseAt * 0.7f) / (collapseAt * 0.3f + 1)));
            smallTitle.setAlpha(q);
            toolbar.setBackgroundColor(withAlpha(BG, (int) (0xF2 * q)));
        });

        // 아래에 떠 있는 알약 모양 버튼 바
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(6), dp(6), dp(6), dp(6));
        GradientDrawable barBg = round(CARD, dp(40));
        barBg.setStroke(Math.max(1, dp(1) / 2), LINE);
        bar.setBackground(barBg);
        bar.setElevation(dp(6));
        if (paired) {
            bar.addView(pillButton("원래대로", false, v -> apply(false)),
                    new LinearLayout.LayoutParams(0, dp(52), 1f));
            primaryBtn = pillButton("셔터음 끄기", true, v -> apply(true));
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(0, dp(52), 1.4f);
            pl.leftMargin = dp(6);
            bar.addView(primaryBtn, pl);
        } else {
            boolean dev = AdbHelper.isDevOptionsOn(this);
            boolean wifi = AdbHelper.isOnWifi(this);
            String label;
            View.OnClickListener action;
            if (!dev) {
                label = "개발자 옵션 켜러 가기";
                action = v -> open(new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS));
            } else if (!wifi) {
                label = "와이파이 연결하기";
                action = v -> open(new Intent(Settings.ACTION_WIFI_SETTINGS));
            } else {
                label = "페어링 시작";
                action = v -> startPairing();
            }
            primaryBtn = pillButton(label, true, action);
            bar.addView(primaryBtn, new LinearLayout.LayoutParams(0, dp(52), 1f));
        }

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(BG);
        frame.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        frame.addView(toolbar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(TOOLBAR_DP), Gravity.TOP));
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        bl.setMargins(dp(20), 0, dp(20), dp(20));
        frame.addView(bar, bl);
        setContentView(frame);
    }

    /** 손을 뗐을 때 제목 영역이 반쯤 걸쳐 있으면 펼침/접힘 중 가까운 쪽으로 붙는 스크롤뷰. */
    private static class SnapScrollView extends ScrollView {
        int snapTarget;
        private boolean touching;
        private final Runnable snap = this::snapIfNeeded;

        SnapScrollView(Context c) {
            super(c);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent ev) {
            int a = ev.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) touching = true;
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                touching = false;
                schedule();
            }
            return super.dispatchTouchEvent(ev);
        }

        @Override
        protected void onScrollChanged(int l, int t, int ol, int ot) {
            super.onScrollChanged(l, t, ol, ot);
            schedule();
        }

        private void schedule() {
            removeCallbacks(snap);
            postDelayed(snap, 120);
        }

        private void snapIfNeeded() {
            if (touching) return;
            int y = getScrollY();
            if (y > 0 && y < snapTarget) smoothScrollTo(0, y < snapTarget / 2 ? 0 : snapTarget);
        }
    }

    private View statusCard() {
        LinearLayout c = card();
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(22), dp(22), dp(22), dp(22));

        FrameLayout iconWrap = new FrameLayout(this);
        statusIconBg = new View(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(withAlpha(GRAY, 0x26));
        statusIconBg.setBackground(bg);
        iconWrap.addView(statusIconBg, new FrameLayout.LayoutParams(dp(52), dp(52)));
        statusIcon = new ImageView(this);
        statusIcon.setImageResource(R.drawable.ic_stat);
        statusIcon.setImageTintList(ColorStateList.valueOf(GRAY));
        iconWrap.addView(statusIcon, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(52), dp(52));
        il.rightMargin = dp(16);
        c.addView(iconWrap, il);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        statusTitle = text("확인 중…", 20, TEXT, true);
        col.addView(statusTitle);
        statusSub = text(" ", 14, SUB, false);
        statusSub.setPadding(0, dp(4), 0, 0);
        statusSub.setLineSpacing(dp(2), 1f);
        col.addView(statusSub);
        c.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return c;
    }

    private View switchRow() {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(22), dp(16), dp(22), dp(16));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text("자동으로 다시 끄기", 17, TEXT, false));
        TextView d = text("재부팅·업데이트 후와 1시간마다 확인해서, 셔터음이 다시 켜져 있으면 알아서 꺼요. (와이파이 연결 시)", 14, SUB, false);
        d.setPadding(0, dp(3), dp(16), 0);
        d.setLineSpacing(dp(2), 1f);
        col.addView(d);
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        sw.setChecked(GuardJobService.isEnabled(this));
        int[][] states = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(states, new int[]{Color.WHITE, Color.WHITE}));
        sw.setTrackTintList(new ColorStateList(states, new int[]{ACCENT, withAlpha(SUB, 0x80)}));
        sw.setOnCheckedChangeListener((b, on) -> GuardJobService.setEnabled(this, on));
        r.addView(sw);
        r.setBackground(rowRipple());
        r.setOnClickListener(v -> sw.toggle());
        return r;
    }

    private View row(String title, String desc, String chip, View.OnClickListener l) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(22), dp(16), dp(22), dp(16));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(title, 17, TEXT, false));
        TextView d = text(desc, 14, chip == null ? ACCENT : SUB, false);
        d.setPadding(0, dp(3), dp(16), 0);
        d.setLineSpacing(dp(2), 1f);
        col.addView(d);
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (chip != null) {
            TextView b = text(chip, 14, ACCENT, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(18), 0, dp(18), 0);
            b.setBackground(ripple(round(TONAL, dp(20)), dp(20)));
            b.setOnClickListener(l);
            r.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)));
        }
        return r;
    }

    private View stepRow(int n, boolean done, String title, String desc) {
        LinearLayout r = new LinearLayout(this);
        r.setPadding(dp(22), dp(16), dp(22), dp(16));
        TextView mark = text(done ? "✓" : String.valueOf(n), 14, done ? Color.WHITE : ACCENT, true);
        mark.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(done ? ACCENT : withAlpha(ACCENT, 0x1F));
        mark.setBackground(circle);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(dp(30), dp(30));
        mlp.rightMargin = dp(16);
        r.addView(mark, mlp);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(title, 17, done ? SUB : TEXT, false));
        TextView d = text(desc, 14, SUB, false);
        d.setPadding(0, dp(3), 0, 0);
        d.setLineSpacing(dp(2), 1f);
        col.addView(d);
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return r;
    }

    private void refreshStatus() {
        String v = AdbHelper.readValueDirect(this);
        if (!AdbHelper.isPaired(this)) trySilentConnect();
        if (v != null) {
            show(v, null);
            return;
        }
        if (!AdbHelper.isPaired(this)) {
            show(null, "처음 설정을 마치면 상태가 표시돼요.");
            return;
        }
        runAsync("확인 중", () -> AdbHelper.readValue(this));
    }

    private void trySilentConnect() {
        new Thread(() -> {
            try {
                AdbHelper.withAdb(this, m -> "");
                ui.post(() -> {
                    if (!busy) {
                        build();
                        refreshStatus();
                    }
                });
            } catch (Exception ignored) {
            }
        }).start();
    }

    private void apply(boolean mute) {
        runAsync(mute ? "셔터음 끄는 중" : "되돌리는 중", () -> AdbHelper.setShutterMuted(this, mute));
    }

    private interface Job { String run() throws Exception; }

    private void runAsync(String working, Job job) {
        if (busy) {
            Toast.makeText(this, "처리 중이에요. 잠시만요.", Toast.LENGTH_SHORT).show();
            return;
        }
        busy = true;
        statusTitle.setText(working + "…");
        statusSub.setText("잠시만 기다려 주세요");
        setDot(GRAY);
        new Thread(() -> {
            String v = null, err = null;
            try {
                v = job.run();
            } catch (Exception e) {
                err = e.getMessage();
            }
            String fv = v, fe = err;
            ui.post(() -> {
                busy = false;
                show(fv, fe);
                if (fe == null && AdbHelper.isPaired(this) && primaryBtn != null
                        && primaryBtn.getText().toString().contains("페어링")) {
                    build();
                    show(fv, null);
                }
            });
        }).start();
    }

    private void show(String value, String error) {
        if (error != null) {
            statusTitle.setText("연결 필요");
            statusSub.setText(error);
            setDot(GRAY);
        } else if ("0".equals(value)) {
            statusTitle.setText("셔터음 꺼짐");
            statusSub.setText("무음·진동 모드에서 촬영음이 나지 않아요.");
            setDot(GREEN);
        } else {
            statusTitle.setText("셔터음 켜짐");
            statusSub.setText(AdbHelper.isPaired(this) ? "‘셔터음 끄기’를 눌러주세요." : "아래 처음 설정을 진행해 주세요.");
            setDot(RED);
        }
    }

    private void setDot(int color) {
        ((GradientDrawable) statusIconBg.getBackground()).setColor(withAlpha(color, 0x26));
        statusIcon.setImageTintList(ColorStateList.valueOf(color));
        statusIcon.setImageResource(color == GREEN ? R.drawable.ic_volume_off
                : color == RED ? R.drawable.ic_volume_up : R.drawable.ic_stat);
    }

    private void startPairing() {
        startForegroundService(new Intent(this, PairingService.class).setAction(PairingService.ACTION_START));
        Toast.makeText(this, "무선 디버깅 › 페어링 코드로 기기 페어링을 누르세요", Toast.LENGTH_LONG).show();
        Intent i = new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
        Bundle args = new Bundle();
        args.putString(":settings:fragment_args_key", "toggle_adb_wireless");
        i.putExtra(":settings:fragment_args_key", "toggle_adb_wireless");
        i.putExtra(":settings:show_fragment_args", args);
        open(i);
    }

    @SuppressWarnings("BatteryLife")
    private void requestUnrestricted() {
        open(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:" + getPackageName())));
    }

    private void open(Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private TextView section(String s) {
        TextView t = text(s, 14, SUB, true);
        t.setPadding(dp(24), dp(28), dp(24), dp(10));
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(CARD, dp(26)));
        c.setClipToOutline(true);
        return c;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2));
        p.leftMargin = dp(22);
        p.rightMargin = dp(22);
        v.setLayoutParams(p);
        return v;
    }

    /** One UI 알약 버튼. filled면 파란 바탕, 아니면 회색 톤 바탕. */
    private TextView pillButton(String label, boolean filled, View.OnClickListener l) {
        TextView b = text(label, 16, filled ? Color.WHITE : TEXT, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(16), 0, dp(16), 0);
        b.setSingleLine(true);
        b.setBackground(ripple(round(filled ? ACCENT : TONAL, dp(26)), dp(26)));
        b.setOnClickListener(l);
        return b;
    }

    private Drawable rowRipple() {
        return new RippleDrawable(ColorStateList.valueOf(withAlpha(TEXT, 0x14)), null,
                new android.graphics.drawable.ColorDrawable(Color.WHITE));
    }

    private Drawable ripple(Drawable content, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(withAlpha(TEXT, 0x22)), content, round(Color.WHITE, radius));
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return t;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
