# Routes / app destinations

This is a native Android single-activity application; navigation is state-driven rather than URL-driven.

| Destination | State | Renderer | Layout |
|---|---:|---|---|
| Home | `activeTab = 0` | `MainActivity.renderHomeTab()` | `buildMainView()` |
| Timeline | `activeTab = 1` | `MainActivity.renderTimelineTab()` | `buildMainView()` |
| Calendar | `activeTab = 2` | `MainActivity.renderVisualTab()` | `buildMainView()` |
| Check-in | `activeTab = 3` | `MainActivity.renderCheckinTab()` | `buildMainView()` |
| Tools sheet | modal | `MainActivity.showToolsSheet()` | `Dialog` |
| Quick notes | modal | `MainActivity.showQuickNotesDialog()` | `Dialog` |
| Widget action | Android activity | `WidgetEventActionActivity` | Dialog theme |

Navigation dispatcher:

```java
private void renderActiveTab() {
    content.removeAllViews();
    if (activeTab == 0) renderHomeTab();
    else if (activeTab == 1) renderTimelineTab();
    else if (activeTab == 2) renderVisualTab();
    else if (activeTab == 3) renderCheckinTab();
    else renderHomeTab();
    UiKit.animateIn(content);
}
```
