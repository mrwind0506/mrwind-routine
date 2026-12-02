# Page dependency trees

## Home dashboard

Entry: `app/src/main/java/com/mstw/misterwind/MainActivity.java` (`renderHomeTab`)

- `MainActivity.java`
  - `ui/UiKit.java`
  - `data/MstwdDatabase.java`
    - `data/MstwdPaths.java`
    - `data/TimeKit.java`
    - `model/Event.java`
    - `model/Tag.java`
    - `model/Countdown.java`
    - `model/FocusTimerState.java`
  - `focus/FocusTimerScheduler.java`
  - `widget/MisterWindWidgetUpdater.java`

## Timeline

Entry: `MainActivity.java` (`renderTimelineTab`)

- `MainActivity.java`
  - `ui/UiKit.java`
  - `data/MstwdDatabase.java`
  - `data/TimeKit.java`
  - `model/Event.java`
  - `model/TimeSegment.java`

## Calendar

Entry: `MainActivity.java` (`renderVisualTab`)

- `MainActivity.java`
  - `ui/UiKit.java`
  - `data/MstwdDatabase.java`
  - `data/TimeKit.java`
  - `model/Event.java`
  - `model/Tag.java`

## Check-in

Entry: `MainActivity.java` (`renderCheckinTab`)

- `MainActivity.java`
  - `ui/UiKit.java`
  - `data/MstwdDatabase.java`
  - `model/CheckinType.java`
  - `model/CheckinRecord.java`
  - `model/CheckinTextCount.java`

## Android home-screen widgets

- `widget/MonthWidgetProvider.java`
  - `widget/MisterWindWidgetUpdater.java`
  - `res/layout/widget_month.xml`
- `widget/WeekWidgetProvider.java`
  - `widget/MisterWindWidgetUpdater.java`
  - `res/layout/widget_week.xml`
- `widget/TodoToggleReceiver.java`
- `widget/WidgetEventActionActivity.java`
