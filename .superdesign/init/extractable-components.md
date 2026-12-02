# Extractable components

## AppShell
- Source: `MainActivity.buildMainView()`
- Category: layout
- Description: Shared header, scrolling content host, tools handle, and app navigation.
- Extractable props: `activeTab`, `isWide`, `pendingCount`
- Hardcoded: app title, navigation labels, icon semantics, spacing.

## BottomNavigation
- Source: `MainActivity.addBottomTab()` / `selectTab()`
- Category: layout
- Description: Four destination navigation bar with active gradient state.
- Extractable props: `activeTab`
- Hardcoded: destination labels and icons.

## TaskRow
- Source: `MainActivity.todoRow()` and `timelineAllDayTodo()`
- Category: basic
- Description: Compact task row with completion control, category color, title, and trailing actions.
- Extractable props: `title`, `category`, `completed`, `color`
- Hardcoded: completion motion and typography.

## FocusTimerCard
- Source: `MainActivity.focusTimerCard()`
- Category: basic
- Description: Timer status, progress, category/task association, and actions.
- Extractable props: `remaining`, `duration`, `running`, `tagName`, `todoName`
- Hardcoded: progress geometry and control labels.

## CalendarWidget
- Source: `widget/MisterWindWidgetUpdater.java`, `res/layout/widget_month.xml`, `res/layout/widget_week.xml`
- Category: layout
- Description: Android month/week home-screen widget with task list.
- Extractable props: `mode`, `selectedDate`, `events`, `todos`
- Hardcoded: widget chrome and RemoteViews constraints.
