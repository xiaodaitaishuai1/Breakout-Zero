# 奶龙守线

Unity 6.0.30f1 LTS 的竖屏守线肉鸽。按住或左右拖动来瞄准，炮台自动射击。电脑可用鼠标、方向键或 A/D 操作。

- 共 10 关，每关 8 波，最长 3 分钟。前 7 波结束时三选一强化，首领于 2:20 登场。
- 射击蓝门可获得伤害或增援。门打满立即发放，未充满的门到达防线时按进度发放。
- 首次通关获得 3 点，重复通关获得 1 点。升级点可购买永久开局属性与技能，保存在本机。
- 击破爆裂奶龙会炸到附近的敌人。装甲奶龙掉甲、远程攻击和首领都有各自的反馈。

## 打开与打包

用 Unity 打开仓库根目录，打开 Assets/Battle.unity 后点击 Play。手机界面可在 Game 面板切到 9:16 查看。

选择 Neon Dash > Build Android Test APK 生成 Builds/DragonDefense.apk。测试包使用包名 com.mobcoding.zerobreakout.prototype，包含 ARM64 与 x86_64，支持 Android Studio 模拟器。批处理入口为 NeonDash.PrototypeBuild.Android。

怪物贴图位于 Assets/Resources/Dragons。可使用 Pillow 运行 Checks/draw-dragons.py 重新生成。

当前机器如果还没有激活 Unity，先在 PowerShell 运行 `& 'E:/Unity/.tools/unity.exe' auth login` 并完成浏览器登录。符合 Unity Personal 条件时，可在阅读并接受其条款后运行 `& 'E:/Unity/.tools/unity.exe' license activate --personal --accept-eula`。
