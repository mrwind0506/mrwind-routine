param([Parameter(Mandatory=$true)][Int64]$Handle,[ValidateSet('desktop','floating')][string]$Mode='desktop')
$ErrorActionPreference='Stop'
Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;
public static class DesktopHost {
    public delegate bool EnumProc(IntPtr hwnd,IntPtr param);
    [DllImport("user32.dll")] public static extern bool EnumWindows(EnumProc callback,IntPtr param);
    [DllImport("user32.dll",CharSet=CharSet.Unicode)] public static extern IntPtr FindWindowEx(IntPtr parent,IntPtr after,string name,string title);
    [DllImport("user32.dll",SetLastError=true)] public static extern IntPtr SetParent(IntPtr child,IntPtr parent);
    [DllImport("user32.dll")] public static extern IntPtr GetParent(IntPtr child);
    [DllImport("user32.dll")] public static extern bool IsWindow(IntPtr hwnd);
    [DllImport("user32.dll",EntryPoint="GetWindowLongPtrW")] public static extern IntPtr GetWindowLongPtr(IntPtr hwnd,int index);
    [DllImport("user32.dll",EntryPoint="SetWindowLongPtrW",SetLastError=true)] public static extern IntPtr SetWindowLongPtr(IntPtr hwnd,int index,IntPtr value);
    [StructLayout(LayoutKind.Sequential)] public struct Rect { public int Left,Top,Right,Bottom; }
    [StructLayout(LayoutKind.Sequential)] public struct Point { public int X,Y; }
    [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr hwnd,out Rect rect);
    [DllImport("user32.dll")] public static extern int MapWindowPoints(IntPtr from,IntPtr to,ref Point point,uint count);
    [DllImport("user32.dll",SetLastError=true)] public static extern bool SetWindowPos(IntPtr hwnd,IntPtr after,int x,int y,int width,int height,uint flags);
    public static IntPtr FindHost() {
        IntPtr host=IntPtr.Zero;
        EnumWindows((hwnd,param)=> {
            if(FindWindowEx(hwnd,IntPtr.Zero,"SHELLDLL_DefView",null)!=IntPtr.Zero) {host=hwnd;return false;}
            return true;
        },IntPtr.Zero);
        return host;
    }
}
'@
$window=[IntPtr]::new($Handle)
if(-not [DesktopHost]::IsWindow($window)) {throw '小组件窗口已关闭'}
$rect=New-Object DesktopHost+Rect
[DesktopHost]::GetWindowRect($window,[ref]$rect) | Out-Null
$point=New-Object DesktopHost+Point
$point.X=$rect.Left; $point.Y=$rect.Top
$parent=[IntPtr]::Zero
$style=[DesktopHost]::GetWindowLongPtr($window,-16).ToInt64()
$originalStyle=$style
$originalParent=[DesktopHost]::GetParent($window)
if($Mode -eq 'desktop') {
    $parent=[DesktopHost]::FindHost()
    if($parent -eq [IntPtr]::Zero) {throw '未找到 Windows 桌面。请使用浮动或置顶模式。'}
    [DesktopHost]::MapWindowPoints([IntPtr]::Zero,$parent,[ref]$point,1) | Out-Null
    $style=($style -band (-bnot 0x80000000L)) -bor 0x40000000L
} else {
    $style=($style -band (-bnot 0x40000000L)) -bor 0x80000000L
}
try {
    [DesktopHost]::SetWindowLongPtr($window,-16,[IntPtr]::new($style)) | Out-Null
    [DesktopHost]::SetParent($window,$parent) | Out-Null
    if([DesktopHost]::GetParent($window) -ne $parent) {throw '桌面挂载失败，请使用浮动模式'}
    if(-not [DesktopHost]::SetWindowPos($window,[IntPtr]::Zero,$point.X,$point.Y,$rect.Right-$rect.Left,$rect.Bottom-$rect.Top,0x0030)) {throw '小组件定位失败'}
    Write-Output 'OK'
} catch {
    # Restore the previous window state if attaching or positioning fails.
    [DesktopHost]::SetWindowLongPtr($window,-16,[IntPtr]::new($originalStyle)) | Out-Null
    [DesktopHost]::SetParent($window,$originalParent) | Out-Null
    $restore=New-Object DesktopHost+Point
    $restore.X=$rect.Left; $restore.Y=$rect.Top
    if($originalParent -ne [IntPtr]::Zero) {
        [DesktopHost]::MapWindowPoints([IntPtr]::Zero,$originalParent,[ref]$restore,1) | Out-Null
    }
    [DesktopHost]::SetWindowPos($window,[IntPtr]::Zero,$restore.X,$restore.Y,$rect.Right-$rect.Left,$rect.Bottom-$rect.Top,0x0030) | Out-Null
    throw
}
