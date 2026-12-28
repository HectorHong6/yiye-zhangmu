# 一叶账目

一叶账目是一款纯本地运行的 Android 记账应用：读取工商银行 95588 发来的动账短信，自动解析、去重、分类，并按月 / 年汇总账单。

<img src="logo/墨绿/adaptive-mask-preview.png" width="160" alt="一叶账目墨绿图标">

## 特点

- **纯本地**：不申请网络权限，不上传任何数据；交易记录只保存在本机 Room 数据库。
- **短信自动入账**：只识别工商银行 95588 短信，实时接收广播；启动或回到前台时自动补收，也可以手动“重新获取之前的信息”回扫收件箱。
- **去重**：按短信指纹判重，重复导入不会覆盖或堆叠旧记录。
- **自动分类**：餐饮、出行、购物、生活服务、留学·生活费、其他六类；内置 500+ 商户词条与通用关键词，支持用户纠正学习，并对陌生商户做本地相似度猜测。
- **退款与余额**：退款短信自动冲减原支出，余额字段用于校验解析结果。
- **账单视图**：月度 / 年度账单、分类占比、净支出趋势、交易详情与分类修改。

## 环境

- JDK 17
- Android SDK（compileSdk 35）
- Gradle Wrapper 8.11.1，AGP 8.7.3，Kotlin 2.1.0

## 构建与测试

```bash
# 运行单元测试
./gradlew :app:testDebugUnitTest

# 构建 Debug APK
./gradlew :app:assembleDebug
```

Windows 下把 `./gradlew` 换成 `gradlew.bat`。首次构建需要联网下载依赖；若未设置 `ANDROID_HOME`，请在工程根目录创建 `local.properties` 并写入 `sdk.dir=...`。

APK 输出路径：`app/build/outputs/apk/debug/app-debug.apk`。

## 使用

1. 安装 APK 并打开应用。
2. 按提示授予“接收短信”和“读取短信”权限。
3. 只有发件人为 95588（及其网关号）的动账短信会被解析；已有短信可通过设置里的“重新获取之前的信息”导入。

## 目录结构

```text
app/src/main/java/com/hongsang/ledger/
  core/      短信解析、分类、退款匹配、商户名猜测
  data/      Room 数据库、DAO 与仓库
  sms/       短信广播接收与收件箱读取
  ui/        Jetpack Compose 界面
app/src/test/  单元测试与分类回归夹具
logo/          两套自适应图标（墨绿 / 黑色），各自含 res/ 与预览图
tools/         离线分析脚本（可选）
```

## 图标

`logo/墨绿/` 为墨绿 `#0C7A3D` 白底版，`logo/黑色/` 为纯黑版；把对应目录里的 `res/` 合并进 `app/src/main/res/` 即可替换应用图标。

## 隐私说明

- 仓库不包含任何真实短信导出、个人账单数据库或本机构建产物；`.gitignore` 已排除 `素材/`、`local.properties`、`.claude/`、构建缓存等。
- 代码示例与测试中的姓名、卡尾号均为虚构值；测试中的商户用于分类回归。
- 请勿把自己导出的短信文件或 `databases/ledger.db` 提交到公开仓库。

## 声明

本项目仅用于个人学习与本地记账，与工商银行官方无关；短信格式可能随银行调整而变化，请以实际账单为准。
