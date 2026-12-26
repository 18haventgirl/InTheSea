# 海里影视 · Android

[Ricebaby_Video](https://github.com/18haventgirl/Ricebaby_Video) 的安卓客户端，原生界面与原生播放器，后端复用已部署的站点实例。

## 功能

**观影**
- 多源聚合搜索，结果流式返回，按相关性和线路延迟排序，可按类型筛选
- 首页标签流推荐，电影 / 剧集分区，标签可隐藏也可自行添加
- 详情页可切换线路，播放失败或卡顿时会跳过缺少当前集的线路，从同一集开头重播
- 超过 36 集时按每组 24 集展示，续播会定位到上次观看的区间
- 首页支持下拉刷新，标签与内容重新拉取
- 倍速、快退快进、全屏横屏、小窗播放
- 播放中左右滑动调进度，左半屏上下滑动调亮度、右半屏调音量，滑动过程实时跟手
- 双击画面暂停/继续；长按右半屏 2x 快进、长按左半屏持续快退，松手自动恢复原速
- 观看进度自动记录，下次打开直接续播

**待看**
- 收藏保存在设备本地，「历史」页独立记录观看进度，点击即可续播

**站点**
- 站点地址已内置，首次打开只需输入口令
- 资源订阅自动就绪，装完直接搜索与播放
- 也可在口令页改用自己的站点地址

## 界面预览

截图取自 Pixel_9（Android 16）实机运行，浅色主题。

| 口令 | 首页 |
| :---: | :---: |
| <img src="docs/screenshots/00-unlock.jpg" alt="首次打开：输入口令进入" width="230"> | <img src="docs/screenshots/01-home.jpg" alt="首页：搜索栏、电影剧集切换与海报推荐流" width="230"> |
| 搜索 | 详情 |
| <img src="docs/screenshots/02-search.jpg" alt="搜索：来源与类型筛选、结果网格" width="230"> | <img src="docs/screenshots/03-detail.jpg" alt="详情：影片信息与线路选集" width="230"> |
| 播放 | 待看 |
| <img src="docs/screenshots/04-player.jpg" alt="播放：竖屏内嵌播放器" width="230"> | <img src="docs/screenshots/05-watchlist.jpg" alt="待看：收藏与观看记录" width="230"> |
| 历史 | |
| <img src="docs/screenshots/06-history.jpg" alt="历史：观看记录与续播" width="230"> | |

<img src="docs/screenshots/07-fullscreen.jpg" alt="全屏播放" width="620">

## 下载

到 [Releases](../../releases) 下载最新的 APK，安装即可。签名固定，后续版本可直接覆盖升级。

首次使用：打开 App 输入口令即可，站点地址与资源订阅已随安装包内置。

## 开发

要求 Android Studio 2026.1.3+、JDK 21+、Android SDK 37。

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
```

将 `JAVA_HOME` 指向 JDK，`ANDROID_HOME` 指向 Android SDK，或在 `local.properties` 中设置 `sdk.dir`。Windows 使用 `gradlew.bat`。首次运行会下载并校验 Gradle，网络代理按需配置在用户目录的 `.gradle/gradle.properties`。

Release 构建开启 R8 和资源压缩。未配置本地 `signing.properties` 时生成未签名 APK。正式发布时请在仓库外保存该版本的 `app/build/outputs/mapping/release/mapping.txt`，便于还原崩溃堆栈。

`main` 为稳定分支，`dev` 为集成分支，功能以 `feature/<里程碑>` 开发后合入并打 tag。仓库只存源码，签名密钥与构建产物不入库。

[M27 验证记录](docs/M27-validation.md) 包含包体积对比、搜索基准测试方法及 Android 8.0 和 16 模拟器的回归结果。

## 说明

- 本项目不含服务端代码，数据采集与代理由站点实例提供
- 收藏与观看记录仅保存在设备本地，多设备之间不同步，卸载即清空
- 暂未实现：弹幕、跳过片头片尾
