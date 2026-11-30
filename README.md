# 零号突围

一款 Android 竖屏街机小游戏。左右拖动无人机编队，在自动前进和射击的同时选择数字门、击碎路障，并在关底击败机械守卫。

## 玩法

- 每关从 1 架无人机起步。穿过人数门扩充编队，也可选择伤害、攻速、射程、护盾和弹道门。避开减员门和尖刺。
- 提前对准补给箱，让编队自动射击。击碎箱子会获得增援。
- 在关底移到路中央，持续射击机械守卫。通关会解锁下一关，并在本机保存每关的最佳成绩。

游戏有五关，安装后可离线游玩。运行设备需使用 Android 7.0 或更新版本。

## 构建

使用 JDK 17 和 Android SDK 36。在 Android Studio 中打开仓库根目录，或在 Windows 终端运行以下命令。

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```
