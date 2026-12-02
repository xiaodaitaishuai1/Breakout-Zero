# 奶龙守线

Unity 6.0.30f1 LTS 的竖屏守线样片。一局最多 20 秒，按住或左右拖动来瞄准，炮台自动射击。电脑可用鼠标、方向键或 A/D 操作。

- 普通奶龙蹦跳推进。
- 装甲奶龙的蓝色护甲碎裂后露出本体，破甲有独立音效。
- 爆裂奶龙带发光核心，击破会炸到附近的怪，结算显示本局最大连爆。

## 打开与打包

用 Unity 打开仓库根目录，打开 Assets/Battle.unity 后点击 Play。手机界面可在 Game 面板切到 9:16 查看。

选择 Neon Dash > Build Android Test APK 生成 Builds/DragonDefense.apk。测试包使用独立包名 com.mobcoding.zerobreakout.prototype，目标架构为 ARM64。批处理入口为 NeonDash.PrototypeBuild.Android。

怪物贴图位于 Assets/Resources/Dragons。可使用 Pillow 运行 Checks/draw-dragons.py 重新生成。

当前机器如果还没有激活 Unity，先在 PowerShell 运行 `& 'E:/Unity/.tools/unity.exe' auth login` 并完成浏览器登录。符合 Unity Personal 条件时，可在阅读并接受其条款后运行 `& 'E:/Unity/.tools/unity.exe' license activate --personal --accept-eula`。
