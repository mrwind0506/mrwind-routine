# Shared layouts

## `MainActivity.buildMainView()`

The single-activity shell is created programmatically. It contains a compact header, a scrolling content host, a tools handle, and four bottom navigation tabs.

```java
private View buildMainView() {
    LinearLayout root = UiKit.vertical(this);
    root.setBackgroundColor(UiKit.PAPER);
    root.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));

    LinearLayout header = UiKit.horizontal(this);
    header.setPadding(UiKit.dp(this, 20), UiKit.dp(this, 18), UiKit.dp(this, 20), UiKit.dp(this, 12));
    LinearLayout heading = UiKit.vertical(this);
    heading.addView(UiKit.text(this, "Mister Wind", 27, UiKit.INK, Typeface.BOLD));
    heading.addView(UiKit.text(this, dateText(LocalDate.now()) + " · 把今天过得清楚一点",
            12, UiKit.MUTED, Typeface.NORMAL));
    header.addView(heading, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    TextView avatar = centerText("MW", 12, Color.WHITE, Typeface.BOLD);
    avatar.setBackground(UiKit.gradient(UiKit.SAGE, Color.rgb(126, 102, 238), 18, this));
    avatar.setElevation(UiKit.dp(this, 3));
    avatar.setOnLongClickListener(v -> { showStorageInfoDialog(); return true; });
    UiKit.makePressable(avatar);
    header.addView(avatar, new LinearLayout.LayoutParams(UiKit.dp(this, 42), UiKit.dp(this, 42)));
    root.addView(header);

    ScrollView scrollView = new ScrollView(this);
    content = UiKit.vertical(this);
    content.setPadding(UiKit.dp(this, 16), UiKit.dp(this, 4), UiKit.dp(this, 16), UiKit.dp(this, 24));
    scrollView.addView(content);
    root.addView(scrollView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

    bottomNav = UiKit.horizontal(this);
    bottomNav.setGravity(Gravity.CENTER);
    bottomNav.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 9), UiKit.dp(this, 12), UiKit.dp(this, 12));
    bottomNav.setBackgroundColor(UiKit.PAPER_LIGHT);
    bottomNav.setElevation(UiKit.dp(this, 10));
    addBottomTab("⌂  首页", 0);
    addBottomTab("↕  时间轴", 1);
    addBottomTab("◫  日历", 2);
    addBottomTab("✓  打卡", 3);
    Button toolsHandle = UiKit.button(this, "⌃  小工具", UiKit.PAPER, UiKit.MUTED);
    toolsHandle.setOnClickListener(v -> showToolsSheet());
    toolsHandle.setTextSize(11);
    root.addView(toolsHandle, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    root.addView(bottomNav, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    return root;
}
```

On desktop-width targets the new dashboard should convert this shell into a left navigation rail plus flexible content rather than stretching the mobile bottom bar.
