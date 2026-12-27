<p align="center">
  <img src="docs/screenshots/inthesea.png" width="288" alt="inthesea">
</p>

<h1 align="center">inthesea · 海里影视 Android 客户端</h1>

<p align="center">
  从海报或关键词找片，按响应速度选线路，接着上次的进度看。
</p>

<p align="center">
  <a href="https://github.com/18haventgirl/InTheSea/releases/download/v0.28.2-M28c/InTheSea-v0.28.2-M28c.apk"><strong>下载 M28c APK</strong></a>
  · <a href="https://github.com/18haventgirl/InTheSea/releases/tag/v0.28.2-M28c">版本说明</a>
  · <a href="https://github.com/18haventgirl/InTheSea/releases/download/v0.28.2-M28c/InTheSea-v0.28.2-M28c.apk.sha256">SHA-256 校验文件</a>
  · <a href="#安装与更新">安装与更新</a>
  · <a href="#播放手势">播放手势</a>
  · <a href="#线路测速">线路测速</a>
  · <a href="#本地构建">本地构建</a>
</p>

> **M28c · 更紧凑的首页，更可靠的续播**　电影、剧集和搜索按钮与手写字标并排显示。返回搜索时保留筛选和滚动位置。播放中断后，即使备用线路稍后才到，播放器也会继续尝试。下次从历史打开时，应用会使用实际播通的线路。

| 首页 | 搜索测速 | 详情选线 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/13-m28c-home.png" width="246" alt="手写字标右侧是电影和剧集切换按钮与圆形搜索入口"> | <img src="docs/screenshots/14-m28c-search.png" width="246" alt="搜索结果按实测响应时间排序，未完成的线路标为测速中"> | <img src="docs/screenshots/15-m28c-detail.png" width="246" alt="详情页保留手选线路，其他线路旁显示实测延迟"> |

上图来自 Android 16 模拟器上的 M28c 正式签名包。海报、推荐内容和线路速度随站点和网络变化。[查看 M28c 验证记录](docs/M28c-validation.md)

## 安装与更新

**从 M28 或 M28b 更新**　直接安装 M28c，无需卸载。包名、签名、权限和访问口令保持不变，保留原有站点、待看和历史记录。

**从 M27 更新**　可直接覆盖安装。内置站点自 M28 起更换了访问口令，更新后请使用分享者提供的新口令验证。使用自建站点的用户继续沿用原配置。

**从 M26 或更早版本更新**　旧版「海里影视」（`com.ricebaby.video`）和新版 inthesea（`com.ricebaby.inthesea`）可以共存。旧版的收藏、观看进度和搜索记录不会自动迁移。

1. 使用 **Android 8.0（API 26）及以上**的手机或平板，打开 [Releases](https://github.com/18haventgirl/InTheSea/releases)，在目标版本的 **Assets** 中下载 `.apk`。
2. 首次启动时输入分享者提供的访问口令。已有兼容站点的用户可以点 **使用自己的站点地址**，填写名称和地址。
3. 等待首页加载。内置站点和资源订阅会自动初始化，搜索结果会随各条线路的响应陆续出现。如果首次设置被中断，重新打开后按提示完成设置即可。

记录只保存在对应应用的本机数据中。**如需查阅原记录，请保留旧版及其数据。** 卸载应用或清除数据会删除该应用的记录。以后更新 inthesea，请使用同包名、同签名的正式安装包。

<details>
<summary>核对安装包和发布签名</summary>

M28c 的版本名为 `0.28.2-M28c`，版本码为 **38**。下载 [SHA-256 校验文件](https://github.com/18haventgirl/InTheSea/releases/download/v0.28.2-M28c/InTheSea-v0.28.2-M28c.apk.sha256)，在下载目录用 PowerShell 运行 `Get-FileHash .\InTheSea-v0.28.2-M28c.apk -Algorithm SHA256`。该 APK 的 SHA-256 应为

```text
05c30a6d5e425f4ee493f759be576f545f6bdac006d4f53e77b174f359bc5036
```

使用 Android SDK 的 `apksigner verify --print-certs InTheSea-v0.28.2-M28c.apk` 检查签名。M27、M28 和 M28c 使用相同的发布证书，证书的 SHA-256 应为

```text
2D45524F74966834B129BE8E6DC7BE8C3F1CDE417C4EC0D3058852C977F61FAC
```

</details>

## 从找片到续播

- **浏览推荐**　切换电影或剧集，横滑标签栏选择分类。下滑浏览时字标和切换栏收起，反向滚动即可唤回。回到顶部下拉刷新，点右侧调节图标可隐藏或添加标签。
- **搜索与筛选**　点海报按片名查找，或点放大镜输入影片、演员、导演。可以多选类型，也可以一键清除筛选。从详情返回时，原来的关键词、筛选和滚动位置都会保留。
- **选线路和集数**　点「全部」展开线路。测速更新时，列表保持展开，当前选择不会随排序改变。超过 36 集时，每 24 集分为一组，续播会定位到相应区间。
- **待看与历史**　点星标加入待看。换线成功后，详情和历史会跟随实际播放的线路。从历史点进影片，可以接着上次的集数和进度播放，也可以单独删除记录。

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

| 深色首页 | 类型筛选 | 标签管理 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/08-night.jpg" width="246" alt="深色模式下的剧集推荐"> | <img src="docs/screenshots/09-filter.jpg" width="246" alt="展开类型筛选，勾选类型并显示匹配数量"> | <img src="docs/screenshots/10-tags.jpg" width="246" alt="标签管理，勾选站点标签或添加自定义标签"> |

| 首次启动 | 待看 | 历史 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/00-unlock.jpg" width="246" alt="首次启动的访问口令页"> | <img src="docs/screenshots/05-watchlist.jpg" width="246" alt="待看页面"> | <img src="docs/screenshots/06-history.jpg" width="246" alt="历史页面"> |

本节保留了早期版本的界面示例。新版首页和搜索入口见页首截图。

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

[M28c 首页、返回与续播验证](docs/M28c-validation.md) · [M28 线路测速、播放器与升级验证](docs/M28-validation.md) · [M27 性能优化记录](docs/M27-validation.md) · [M27 界面与交互验证](docs/M27-ui-validation.md)
