<p align="center">
  <img src="docs/screenshots/inthesea.png" width="288" alt="inthesea">
</p>

<h1 align="center">inthesea · 海里影视 Android 客户端</h1>

<p align="center">
  在海报里选片，跨线路搜索，从上次停下的地方继续看。
</p>

<p align="center">
  <a href="https://github.com/18haventgirl/RicebabyVideo-Android/releases/latest"><strong>下载最新版 APK</strong></a>
  · <a href="#安装与更新">安装与更新</a>
  · <a href="#播放手势">播放手势</a>
  · <a href="#本地构建">本地构建</a>
</p>

> **M27 起可与旧版共存。** 新版桌面名称为 **inthesea**（`com.ricebaby.inthesea`），使用新的发布签名。M26 及以前的 **海里影视**（`com.ricebaby.video`）可以继续保留。首次使用新版需要重新输入访问口令或设置站点。旧版的收藏、观看进度和搜索记录不会自动迁移。

| 首页 | 类型筛选 | 深色详情 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/01-home.jpg" width="246" alt="浅色首页，手写字标、电影和剧集切换、推荐海报"> | <img src="docs/screenshots/09-filter.jpg" width="246" alt="搜索结果上方展开类型筛选，勾选类型并显示匹配数量"> | <img src="docs/screenshots/03-detail.jpg" width="246" alt="深色详情页，选中播放线路和剧集，下方显示播放按钮"> |

## 安装与更新

1. 使用 **Android 8.0（API 26）及以上**的手机或平板，打开 [Releases](https://github.com/18haventgirl/RicebabyVideo-Android/releases)，在目标版本的 **Assets** 中下载 `.apk`。
2. 首次启动时输入分享者提供的访问口令。已有兼容站点的用户可以点 **使用自己的站点地址**，填写名称和地址。
3. 等待首页加载。内置站点和资源订阅会自动初始化，搜索结果会随各条线路的响应陆续出现。如果首次设置被中断，重新打开后按提示完成设置即可。

记录只保存在对应应用的本机数据中。**如需查阅原记录，请保留旧版及其数据。** 卸载应用或清除数据会删除该应用的记录。以后更新 inthesea，请使用同包名、同签名的正式安装包。

<details>
<summary>核对安装包和发布签名</summary>

M27 的 `.sha256` 文件记录了 APK 的 SHA-256。在下载目录用 PowerShell 运行 `Get-FileHash .\InTheSea-v0.27.0-M27.apk -Algorithm SHA256`，将结果与校验文件中的值比对。用 Android SDK 的 `apksigner verify --print-certs InTheSea-v0.27.0-M27.apk` 检查安装包时，M27 发布证书的 SHA-256 应为

```text
2D45524F74966834B129BE8E6DC7BE8C3F1CDE417C4EC0D3058852C977F61FAC
```

</details>

## 从找片到续播

- **浏览推荐**　切换电影或剧集，横滑标签栏选择分类。下滑浏览时字标和切换栏收起，反向滚动即可唤回。回到顶部下拉刷新，点右侧调节图标可隐藏或添加标签。
- **搜索与筛选**　点海报按片名查找，或从搜索入口输入影片、演员、导演。结果先按相关性分组，同档优先展示响应更快的来源。可以多选类型，也可以一键清除筛选。
- **选线路和集数**　进入详情展开全部线路。超过 36 集时按每 24 集一组展示，续播会定位到相应区间。线路不可用时，播放器会尝试其他包含当前集的线路。
- **待看与历史**　点星标加入待看。从历史页进入详情可以继续播放，也可以单独删除观看记录。

<details>
<summary>查看更多界面</summary>

| 深色首页 | 搜索结果 | 标签管理 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/08-night.jpg" width="246" alt="深色模式下的剧集推荐"> | <img src="docs/screenshots/02-search.jpg" width="246" alt="多来源搜索结果，同名影片按来源区分"> | <img src="docs/screenshots/10-tags.jpg" width="246" alt="标签管理，勾选站点标签或添加自定义标签"> |

| 首次启动 | 待看 | 历史 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/00-unlock.jpg" width="246" alt="首次启动的访问口令页"> | <img src="docs/screenshots/05-watchlist.jpg" width="246" alt="待看页面"> | <img src="docs/screenshots/06-history.jpg" width="246" alt="历史页面"> |

以上截图来自 Android 16 模拟器。海报、推荐内容和可用线路取决于站点响应。

</details>

## 播放手势

| 操作 | 效果 |
| --- | --- |
| 单击画面 / 双击画面 | 显示或隐藏控制栏 / 暂停或继续播放 |
| 左右滑动 | 预览目标时间，松手后跳转 |
| 在左半屏上下滑动 | 调节亮度 |
| 在右半屏上下滑动 | 调节音量 |
| 长按右半屏 / 左半屏 | 临时以 2 倍速播放 / 持续快退，松手恢复 |
| 点控制栏的倍速、全屏或小窗按钮 | 切换播放速度、横屏观看或进入系统画中画 |

<details>
<summary>查看播放器控件</summary>

<img src="docs/screenshots/07-fullscreen.jpg" width="760" alt="全屏播放器的进度条和操作按钮">

<img src="docs/screenshots/04-player.jpg" width="250" alt="竖屏播放器展开倍速选择菜单">

为展示高亮画面上的控件，播放器截图使用了本地生成的静音测试色条。测试片不随安装包分发。

</details>

## 本地构建

客户端使用 Kotlin、Jetpack Compose、Media3、Room 和 DataStore。站点接口与代理由 [Ricebaby_Video](https://github.com/18haventgirl/Ricebaby_Video) 的兼容实例提供。本仓库只包含 Android 客户端。

本项目使用 JDK 21、Android SDK 37 和仓库自带的 Gradle Wrapper 验证。将 `JAVA_HOME` 指向 JDK，设置 `ANDROID_HOME` 或在根目录的 `local.properties` 中填写 `sdk.dir`。

```bash
# macOS / Linux
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

```powershell
# Windows PowerShell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

调试包位于 `app/build/outputs/apk/debug/`。它与正式版使用相同的包名、不同的签名。建议使用单独的模拟器调试，以保留正式版的数据。

### 发布构建

运行 `:app:assembleRelease :app:lintRelease`，产物位于 `app/build/outputs/apk/release/`。Release 默认启用 R8 和资源压缩。

- 未配置签名时，Gradle 只生成未签名 APK。
- 将密钥库和 `signing.properties` 保存在仓库外，设置环境变量 `INTHESEA_SIGNING_PROPERTIES` 指向该配置文件的绝对路径。未设置变量时，Gradle 会尝试读取项目根目录下被 Git 忽略的 `signing.properties`。所需字段见[构建配置](app/build.gradle.kts)。
- 发布前核对包名、版本码和证书。单独保存对应版本的 `app/build/outputs/mapping/release/mapping.txt`，供崩溃堆栈还原使用。
- 请勿提交密钥、口令、签名配置或 APK。应用安装包通过 GitHub Releases 分发。

[性能优化记录](docs/M27-validation.md) · [界面与交互验证](docs/M27-ui-validation.md)
