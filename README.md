# 零号突围

一款 Android 竖屏守线射击肉鸽。首页点「开始守线」，从一架无人机出发，挡住八波敌袭。

## 玩法

- 左右拖动编队。子弹会略微偏向附近的目标，可以飞到战场上沿。远程敌人的红色预警标出攻击落点，横移可以躲开。
- 敌人越过防线会消耗爱心。首领在 2:20 登场，须在 3:00 前击败。暂停和选择强化时冻结倒计时。
- 射击蓝色强化牌来充能。击破精英获得宝箱，每次从随机强化中选一项。连锁闪电最多升到三级，等级越高，能跳到的敌人越多、伤害越高。
- 首页的「经典关卡」可进入原有的五关数字门玩法。

游戏可离线游玩，支持 Android 7.0 或更新版本。

## 构建

使用 JDK 17 和 Android SDK 36。在 Android Studio 中打开仓库根目录，或在 Windows 终端运行以下命令。

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```
