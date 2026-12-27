<p align="center">
  <img src="docs/screenshots/inthesea.png" width="288" alt="inthesea">
</p>

<h1 align="center">inthesea · 海里影视 Android 客户端</h1>

<p align="center">
  从海报或关键词找片，按响应速度选线路，在手机和电视之间接着看。
</p>

<p align="center">
  <a href="https://github.com/18haventgirl/InTheSea/releases/download/v0.28.4-M28e/InTheSea-v0.28.4-M28e.apk"><strong>下载 M28e APK</strong></a>
  · <a href="https://github.com/18haventgirl/InTheSea/releases/tag/v0.28.4-M28e">版本说明</a>
  · <a href="https://github.com/18haventgirl/InTheSea/releases/download/v0.28.4-M28e/InTheSea-v0.28.4-M28e.apk.sha256">SHA-256 校验文件</a>
  · <a href="#安装与更新">安装与更新</a>
  · <a href="#局域网投屏">局域网投屏</a>
  · <a href="#播放手势">播放手势</a>
  · <a href="#线路测速">线路测速</a>
  · <a href="#本地构建">本地构建</a>
</p>

> **M28e · 把正在看的视频投到电视**　点播放器右上角的投屏图标，选择同一网络下的 DLNA 设备。手机可以遥控播放、调整进度和选集。这一版也修复了打开搜索时页面上跳的问题，为长片名留出更多横向空间。

| 首页片名 | 选择投屏设备 | 手机遥控 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/19-m28e-home.png" width="246" alt="首页把查找片源移到评分旁，为片名留出一整行"> | <img src="docs/screenshots/20-m28e-devices.png" width="246" alt="选择投屏设备面板列出可用的模拟电视和手动输入 IP 的入口"> | <img src="docs/screenshots/21-m28e-remote.png" width="246" alt="投屏遥控页显示电视播放进度、暂停、快进快退和选集按钮"> |

截图来自 Android 16 和 17 模拟器。投屏演示使用模拟接收端和本地生成的静音测试片。[查看 M28e 验证记录](docs/M28e-validation.md)

## 安装与更新

**从 M28 至 M28d 更新**　直接安装 M28e，无需卸载。包名、签名和访问口令保持不变，原有站点、待看和历史记录会保留。Android 17 及以上首次使用投屏时，可在投屏面板中授权访问本地网络。

**从 M27 更新**　可直接覆盖安装。内置站点自 M28 起更换了访问口令，更新后请使用分享者提供的新口令验证。使用自建站点的用户继续沿用原配置。

**从 M26 或更早版本更新**　旧版「海里影视」（`com.ricebaby.video`）和新版 inthesea（`com.ricebaby.inthesea`）可以共存。旧版的收藏、观看进度和搜索记录不会自动迁移。

1. 使用 **Android 8.0（API 26）及以上**的手机或平板，打开 [Releases](https://github.com/18haventgirl/InTheSea/releases)，在目标版本的 **Assets** 中下载 `.apk`。
2. 首次启动时输入分享者提供的访问口令。已有兼容站点的用户可以点 **使用自己的站点地址**，填写名称和地址。
3. 等待首页加载。内置站点和资源订阅会自动初始化，搜索结果会随各条线路的响应陆续出现。如果首次设置被中断，重新打开后按提示完成设置即可。

记录只保存在对应应用的本机数据中。**如需查阅原记录，请保留旧版及其数据。** 卸载应用或清除数据会删除该应用的记录。以后更新 inthesea，请使用同包名、同签名的正式安装包。

<details>
<summary>核对安装包和发布签名</summary>

M28e 的版本名为 `0.28.4-M28e`，版本码为 **40**。下载 [SHA-256 校验文件](https://github.com/18haventgirl/InTheSea/releases/download/v0.28.4-M28e/InTheSea-v0.28.4-M28e.apk.sha256)，在下载目录用 PowerShell 运行 `Get-FileHash .\InTheSea-v0.28.4-M28e.apk -Algorithm SHA256`。该 APK 的 SHA-256 应为

```text
99b66c17c16ccfbf155b756779195fd2587b87c75b2ccc15e3bb974c21a8c0e3
```

使用 Android SDK 的 `apksigner verify --print-certs InTheSea-v0.28.4-M28e.apk` 检查签名。M27 至 M28e 使用相同的发布证书，证书的 SHA-256 应为

```text
2D45524F74966834B129BE8E6DC7BE8C3F1CDE417C4EC0D3058852C977F61FAC
```

</details>

## 局域网投屏

1. 让手机和电视或机顶盒连接同一局域网，在电视上开启 **DLNA 媒体接收**。电视也可以通过网线连接同一路由器。
2. 在手机上播放视频，轻点画面，点右上角的 **投屏**。在 Android 17 及以上，点 **允许访问本地网络** 后按系统提示授权。不授权也可以继续在手机上播放。
3. 核对设备名称和 IP，选择自己的电视。手机会把当前视频地址发送给所选设备，电视自行取流。请只选择可信设备。
4. 在 **投屏遥控** 中暂停、继续、快进或快退 10 秒，也可以拖动进度条或切换集数。点 **结束投屏，返回手机**，手机会按电视最近回报的进度接着播。电视暂停时切回，手机也保持暂停。

<details>
<summary>找不到电视、无法播放或连接中断怎么办？</summary>

- **找不到设备**　确认电视支持 DLNA，手机与电视在同一 IPv4 网段，路由器允许设备互相访问。点刷新，或点 **手动输入电视 IP**，也可以填写电视提供的 HTTP 设备描述地址。仅支持 AirPlay 或 Chromecast 的设备无法通过本功能连接。
- **电视无法播放或调整进度**　电视要能直接访问视频地址，并支持对应的视频格式和编码。部分设备只支持从头播放或不支持拖动进度。可以切回手机，在详情页选择其他线路后重试。
- **连接中断**　重新连接电视所在的网络，点 **重试停止**。如果选择 **仅断开，手机保持暂停**，请在电视上确认是否还在播放，并按需手动停止。

只在打开设备选择面板时查找电视。手机应用退到后台后暂停查询电视状态，回到前台后恢复。投屏无需录制手机屏幕。

</details>

## 从找片到续播

- **浏览首页**　切换电影或剧集，横滑标签栏选择分类。下滑浏览时字标和切换栏收起，反向滚动即可唤回。回到顶部下拉刷新，点右侧调节图标可隐藏或添加标签。
- **发起搜索**　点放大镜，输入片名、演员或导演，也可以直接点一条搜索历史。点首页海报会立即搜索对应片名。
- **继续浏览结果**　可以多选影片类型，也可以一键清除筛选。看过详情后，用系统返回或左上角返回键继续浏览刚才的列表。
- **选线路和集数**　点「全部」展开线路。测速更新时，列表保持展开，当前选择不会随排序改变。超过 36 集时，每 24 集分为一组，续播会定位到相应区间。
- **待看与历史**　点星标加入待看。换线成功后，详情和历史会跟随实际播放的线路。从历史点进影片，可以接着上次的集数和进度播放，也可以单独删除记录。

### 「为你推荐」如何选片

本机有至少两条带影片类型的观看记录后，首页会出现「为你推荐」。应用按最常看的类型匹配当前站点的标签。例如，常看国产剧时，在电影页推荐「华语」，在剧集页推荐「国产剧」。

如果站点没有对应标签，或偏好标签的首屏没有有效影片，应用会优先尝试同类的「热门」片单。翻页沿用首屏实际显示的分类，下拉刷新时再根据观看记录重新选择。手动选定的标签不会被替换。网络请求失败时，可以点「重试」。

### 线路测速

结果会陆续显示，首屏无需等所有线路测完。看海报右上角就能了解检测状态。

| 标记 | 含义 |
| --- | --- |
| **234ms** 或 **1.2s** | 手机经当前站点代理读取播放入口的实测耗时。数值越小，入口响应越快。 |
| **测速中** | 正在检查。可以继续浏览，结果会自动更新。 |
| **待确认** | 请求超时或暂时无法识别入口内容，在匹配程度相同的结果中靠后显示。 |
| 暂无标记 | 尚未检查，先按搜索响应时间排列。优先检测首屏，滑动或筛选时会继续检查。 |

应用优先显示片名完全匹配的结果。匹配程度相同时，已测通的线路按响应时间从短到长排列。确认失效的入口会从结果、类型计数和详情备选中移除。全部失效时可以点「重新搜索」。

详情加载失败或没有可播剧集时，应用会优先尝试响应快的同名线路，每次点选最多尝试三条。若双方都标明了年份，年份不同的同名影片不会互相换线。正常播放时，新测出的快线只作为备选。播放中断后，播放器会尝试包含当前集的其他线路，包括本次搜索中稍后返回的线路。

测速只读取少量文件头或播放清单，无法保证每一集或每个分片都可播放。在 [M28 的 48 次模拟器对照测试](docs/M28-validation.md#搜索速度和线路筛选)中，手动搜索和点海报的首张可点击结果中位耗时分别增加了 9 和 6 毫秒。实际速度随网络变化。

<details>
<summary>查看更多界面</summary>

| 剧集推荐 | 首页点放大镜 | 从详情返回搜索 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/16-m28d-recommend.png" width="246" alt="剧集页选中为你推荐，显示本次推荐的海报与片名"> | <img src="docs/screenshots/17-m28d-new-search.png" width="246" alt="首页打开搜索，输入框为空，下面保留可点击的搜索历史"> | <img src="docs/screenshots/18-m28d-results.png" width="246" alt="详情返回后，原来的搜索词、筛选条件和浏览位置仍然保留"> |

| 电影首页 | 线路测速 | 详情选线 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/13-m28c-home.png" width="246" alt="电影首页的影片海报和标签栏"> | <img src="docs/screenshots/14-m28c-search.png" width="246" alt="海报角标显示线路实测延迟或测速中"> | <img src="docs/screenshots/15-m28c-detail.png" width="246" alt="详情页显示可切换的线路与集数"> |

| 深色首页 | 类型筛选 | 标签管理 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/08-night.jpg" width="246" alt="深色模式下的剧集推荐"> | <img src="docs/screenshots/09-filter.jpg" width="246" alt="展开类型筛选，勾选类型并显示匹配数量"> | <img src="docs/screenshots/10-tags.jpg" width="246" alt="标签管理，勾选站点标签或添加自定义标签"> |

| 首次启动 | 待看 | 历史 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/00-unlock.jpg" width="246" alt="首次启动的访问口令页"> | <img src="docs/screenshots/05-watchlist.jpg" width="246" alt="待看页面"> | <img src="docs/screenshots/06-history.jpg" width="246" alt="历史页面"> |

本节保留了早期版本的界面示例。推荐和搜索流程见 [M28d 验证记录](docs/M28d-validation.md)。

</details>

## 播放手势

切集后返回详情，续播按钮会同步到最近播放的一集。如果设备解码失败且存在备用视频解码器，应用会先在该线路上尝试兼容解码，保留进度和暂停状态。

| 操作 | 效果 |
| --- | --- |
| 单击画面 / 双击画面 | 显示或隐藏控制栏 / 暂停或继续播放 |
| 左右滑动 | 预览目标时间，松手后跳转 |
| 在左半屏上下滑动 | 调节亮度 |
| 在右半屏上下滑动 | 调节音量 |
| 长按右半屏 / 左半屏 | 临时以 2 倍速播放 / 持续快退，松手恢复 |
| 点控制栏的倍速、全屏或小窗按钮 | 切换播放速度、横屏观看或进入系统画中画 |
| 点左上角返回或使用系统返回 | 全屏时先回到竖屏播放器，再返回影片详情 |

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

[M28e 投屏与升级验证](docs/M28e-validation.md) · [M28d 推荐与搜索验证](docs/M28d-validation.md) · [M28c 首页、返回与续播验证](docs/M28c-validation.md) · [M28 线路测速、播放器与升级验证](docs/M28-validation.md) · [M27 性能优化记录](docs/M27-validation.md) · [M27 界面与交互验证](docs/M27-ui-validation.md)
