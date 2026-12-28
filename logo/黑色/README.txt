一叶账目 Android 自适应图标包
把 res/ 整个合并进工程的 res/ 即可。
- mipmap-anydpi-v26: Android 8+ 自适应图标 XML (ic_launcher / ic_launcher_round)
- mipmap-anydpi-v33: Android 13+ 带 monochrome 单色层 (主题图标)
- mipmap-mdpi..xxxhdpi: 前景(透明)/背景(纯黑)/合并版/单色层, 108dp 画布五档密度; ic_launcher.png 为旧版 48dp 图标
- ic_launcher_foreground.svg: 前景矢量源文件
主体跨度 50dp, 位于 66dp 安全区内, 圆形/圆角/ squircle 遮罩下均不裁切。
