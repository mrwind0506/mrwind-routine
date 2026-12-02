# Theme token summary

- Framework: native Android View system, programmatic Java UI, XML only for widgets/resources.
- Fonts: platform sans-serif; bold display 22–46sp; body 13–15sp; caption 11–12sp.
- Existing background: `#F7F8FC`; surface `#FFFFFF`; divider `#E2E6F0`.
- Existing ink: `#192034`; secondary `#566176`; muted `#828DA3`.
- Existing primary: `#5B6DF6`; success `#2FB888`; danger `#F06464`.
- Radius: controls 13–14dp; cards 22dp; circular avatar 18dp.
- Elevation: cards 2–4dp; bottom navigation 10dp.
- Motion: 180ms layout transition, 240ms completion slide, 260–320ms staggered entrance.
- Layout: 16–20dp screen inset, 8–14dp component gap, mobile-first single column.

## Raw source — `app/src/main/res/values/colors.xml`

```xml
<resources>
    <color name="mw_paper">#F7F8FC</color>
    <color name="mw_paper_deep">#E2E6F0</color>
    <color name="mw_ink">#192034</color>
    <color name="mw_sepia">#566176</color>
    <color name="mw_sage">#5B6DF6</color>
    <color name="mw_rust">#F06464</color>
    <color name="mw_brass">#2FB888</color>
</resources>
```

## Raw source — `app/src/main/res/values/styles.xml`

```xml
<resources>
    <style name="AppTheme" parent="@android:style/Theme.Material.Light.NoActionBar">
        <item name="android:fontFamily">sans</item>
        <item name="android:windowLightStatusBar">true</item>
        <item name="android:navigationBarColor">@color/mw_paper</item>
        <item name="android:colorAccent">@color/mw_sage</item>
    </style>
    <style name="WidgetActionTheme" parent="@android:style/Theme.Material.Light.Dialog.Alert">
        <item name="android:fontFamily">sans</item>
        <item name="android:colorAccent">@color/mw_sage</item>
    </style>
</resources>
```

## New requested direction

Use an airy blue-lilac app background, warm ivory paper surfaces, pale gray dot-grid texture, and low-saturation pink/blue/yellow/mint category colors. Green is the active-day and completion accent. Avoid gradients in the task workspace; depth should come from tonal layers and a soft single shadow.
