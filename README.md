# 旅途记录 TourRecord

一个把相册照片自动整理成「城市旅行记录」的 Android App：首页用高德地图按当前缩放层级展示国家/省/市/区县圆环，点击圆环查看对应层级的时间段、照片墙，并可以写图文游记。

- 语言/UI：Kotlin + Jetpack Compose + Material 3
- 地图：高德地图 Android SDK
- 本地存储：SQLite（照片识别索引）+ 应用私有目录（游记照片）

## 功能

### 1. 相册自动识别

- 从 MediaStore 读取照片的拍摄时间、GPS（Android 10+ 直接读 MediaStore，旧系统/缺失时回退 EXIF）。
- 识别结果写入 SQLite（`photo_index.db`），**不会每次启动都重新读取所有照片**。
- 每次打开 App：
  - 先从数据库立即恢复上次结果；
  - 后台与 MediaStore 比对，只处理**新增、修改、删除**的文件；
  - 顶部显示「正在识别最新图片…（N 张）」。
- 没有 GPS 的照片会保留在数据库中，但不会出现在地图/城市分组里。

### 2. 按城市聚合

- 照片先做空间聚类，再归属到城市/县：
  - 优先使用内置城市/县级目的地坐标表（约 170 个常用城市与旅行目的地）做最近城市匹配；
  - 内置表查不到时，用高德逆地理兜底识别最近的县/市；县、旗、林区、特区会直接作为地点名（例如「连城县」），结果会缓存；
  - 省级聚合不依赖地点是否已命名：未识别/坐标点会用最近城市推断所属省份，因此该省所有照片都会进入省圆环；
  - 同一个城市的所有空间聚类会合并成**一个城市地点**，地图上只打一个点；
  - 例如平潭北线、南线、连城县南北两个点，即使空间上相隔较远，也会按同一城市/县合并。
- 支持手动修正（按单张照片）：
  - 打开某个时间段的照片墙，点开需要修正的照片；
  - 在照片查看页右上角点「改城市」；
  - 输入城市名或从候选（深圳、广州、上海、北京、杭州、平潭…）中选择；
  - 只修改这一张照片，保存后它会归入正确城市，并和该城市其他照片合并；也可以「恢复自动」。
- 时间规则：
  - 同一城市内按拍摄时间排序；
  - **相邻两张照片间隔不超过 7 天**即属于同一时间段；
  - 恰好 7 天仍合并，超过 7 天才开新段；
  - 规则作用于相邻照片，所以 11.1、11.5、11.8 同段，11.9 会新开一段。
- 时间段列表按时间**降序**展示（最新在前）。

### 3. 高德中国地图（圆环随缩放层级变化）

- 初始以**中国视野**（zoom 4）显示，并平移到访问城市附近，不因境外照片自动缩放到全球。
- 圆环按地图缩放层级动态聚合：
  - **国家**（zoom < 5）：只显示一个「中国」圆环，并把有照片的省份区域填充浅绿色（放大后保留）；
  - **省份**（zoom 5–7）：每个省一个圆环（如「广东省」）；
  - **城市**（zoom 7–9.5）：每个城市一个圆环（如「深圳」）；
  - **区县**（zoom ≥ 9.5）：通过高德行政区查询把城市照片拆到区县（如深圳 → 南山区/福田区）；平潭这类县级目的地保持县圆环；查询失败或离线时回退为城市圆环。区县查询按城市缓存，只在放大到该层级时触发，不阻塞地图交互。
- 点击任意层级圆环 → 该层级的时间段列表；城市修正不在地点弹窗里，而是在时间段照片详情中按单张照片修改。
- 每个圆环由两部分组成：15dp 天蓝色固定标记 + 按层级/照片分布计算的地理圆环。
- 省级边界已内置在 APK 中（DataV GeoAtlas 中国省级 GeoJSON），不再逐省请求高德，避免限流导致只画出部分省份；只对 34 个省级行政区生效，伪省份会被忽略。
- 浅绿色在**所有缩放层级**都保留：国家级看全国，放大到省/市/区县后访问省份区域仍然显示。
- 地图右下角有 + / − 缩放按钮；手动缩放跨过层级阈值时，圆环自动切换。
- 未配置高德 Key 时，地图区域显示配置提示，但下方仍可浏览城市列表、照片和游记。

### 4. 时间段照片页

- 展示该时间段的照片墙；
- 点击照片全屏查看，支持左右翻页、双指缩放、双击放大；
- 右上角「写游记 / 继续游记」进入游记；
- 时间段页、游记列表/编辑/预览都以覆盖层压在首页上；首页和高德 MapView 始终常驻，从任何页面返回都不会重建地图。

### 5. 图文游记

- 游记列表、编辑、预览；
- 支持标题、正文、从相册添加照片（复制到应用私有目录，避免相册删除后失效）；
- 保存、删除、恢复编辑；
- 从时间段进入时自动带入城市、时间范围，并预填「在XX的旅行」标题。

## 界面截图

| 国家层级（一个中国圆环） | 省份层级（每省一个圆环） |
| --- | --- |
| ![国家层级](docs/map.png) | ![省份层级](docs/province.png) |

| 城市层级（每市一个圆环） | 到访城市列表 |
| --- | --- |
| ![城市层级](docs/city.png) | ![城市列表](docs/cities.png) |

| 城市时间段（降序） | 游记预览 |
| --- | --- |
| ![时间段](docs/periods.png) | ![游记](docs/journal.png) |

## 快速开始

### 环境

- Android Studio（使用自带的 JBR 即可）
- JDK 17+
- Android SDK：compileSdk 37、minSdk 24、targetSdk 37
- Gradle 9.6（项目自带 wrapper）

### 配置高德 Key

地图必须配置高德 Android Key，否则只显示城市列表。

1. 到 [高德开放平台](https://console.amap.com/) 创建应用，添加 Android 平台。
2. 包名填写：`com.wilin.tourrecord`
3. 签名 SHA1 用项目内的调试证书获取：

```bash
keytool -list -v \
  -keystore keystore/debug.keystore \
  -alias androiddebugkey \
  -storepass android
```

4. 在项目根目录 `local.properties` 中添加（该文件不会提交到版本库）：

```properties
amap.api.key=你的高德Android Key
```

5. 重新构建并安装。首次进入地图会弹出高德隐私政策确认，同意后地图才会初始化。

> Key 也可以通过 Gradle 属性或环境变量注入：
> `./gradlew assembleDebug -Pamap.api.key=xxx` 或 `AMAP_API_KEY=xxx ./gradlew assembleDebug`。
> **不要把真实 Key 提交到仓库。**
>
> 修改 Key 后建议执行 `./gradlew clean :app:assembleDebug` 再安装，避免构建缓存复用旧的 BuildConfig/Manifest。

### 构建

```bash
./gradlew :app:assembleDebug
```

APK 输出：`app/build/outputs/apk/debug/app-debug.apk`

### 测试

```bash
./gradlew :app:testDebugUnitTest
```

包含 32 个 JVM 单元测试：空间聚类、城市合并、7 天时间段规则、城市索引、连城县跨聚类合并、邻县边界、省份兜底聚合、伪省份过滤、WGS-84 → GCJ-02 坐标转换、地图层级聚合、区县拆分。

## 设计说明

### 数据流

```text
MediaStore 元数据（ID / 时间 / GPS / 修改时间 / 大小）
        │  仅处理新增或变化
        ▼
SQLite photo_index（时间、GPS、手动城市）
        │
        ├─ 未手动修改：空间聚类 → 最近城市（内置索引）→ 同城合并
        └─ 手动修改：直接按指定城市分组
        │
        ▼
PlaceGroup（城市）
        │  同城照片按拍摄时间排序，相邻间隔 > 7 天开新段
        ▼
TimePeriod（时间段，内部升序；UI 降序展示）
```

### 增量识别

数据库字段：

| 字段 | 说明 |
| --- | --- |
| `media_id` | MediaStore 图片 ID |
| `date_millis` | 拍摄时间（缺失时用入库时间/EXIF） |
| `latitude` / `longitude` | WGS-84 坐标 |
| `date_modified` / `size` | 用于判断文件是否变化 |
| `manual_city` / `manual_latitude` / `manual_longitude` | 用户手动修正的城市与城市中心 |

- 首次启动：数据库为空 → 处理全部照片，顶部提示识别进度。
- 后续启动：只处理新增/修改照片；删除的照片从数据库移除。
- 未变化的照片不会重新打开文件、不会重复解析 EXIF。
- 手动修改的城市在重新扫描后仍会保留。

### 城市粒度

- 内置约 170 个常用城市、县级市/县/旅行目的地，最近 70 km 内匹配。
- 按城市（或县级目的地）合并，因此：
  - 深圳的南山区、福田区照片 → 一个「深圳」点；
  - 平潭北线、南线 → 一个「平潭」点；
  - 杭州西湖与千岛湖相距较远，会分别归到「杭州」「淳安」。
- 内置表未覆盖的地方会显示为坐标地点，可在时间段照片详情中按单张照片手动修正城市。
- 手动修改作用于该城市分组下的所有照片，修改后立即重新聚合。

### 地图与坐标

- 照片 EXIF 是 WGS-84，高德地图/圆环使用 GCJ-02，代码里做了坐标转换，避免国内偏移。
- 地图初始以中国视野（zoom 4）并平移到访问城市；不做全球自动取景，圆环随缩放层级切换。
- 区县层级使用高德行政区查询获取区县中心；照片按最近区县中心分组，查询失败时保留城市圆环。
- 固定圆环约 15dp；国家/省级地理圆环统一为 10 km（不再按行政范围放大），城市用照片散布（1.5–30 km），区县用区县内照片散布（1.5–20 km）。

## 权限

- `READ_MEDIA_IMAGES`（Android 13+）/ `READ_EXTERNAL_STORAGE`（≤ Android 12）
- `READ_MEDIA_VISUAL_USER_SELECTED`（Android 14+ 部分照片授权）
- `ACCESS_MEDIA_LOCATION`：读取照片 GPS 所必需
- `INTERNET`、`ACCESS_NETWORK_STATE`、`ACCESS_WIFI_STATE`：高德地图

照片只在本机处理；除地图瓦片请求外不上传照片。

## 目录结构

```text
app/src/main/java/com/wilin/tourrecord/
├── MainActivity.kt
├── TourRecordApp.kt
├── data/
│   ├── TourRepository.kt          # 增量同步 / 城市聚合 / 手动城市
│   ├── geo/
│   │   ├── PlaceClusterer.kt      # 空间聚类 + 7 天时间段
│   │   ├── ChinaCities.kt         # 内置城市索引
│   │   └── CoordinateTransform.kt # WGS-84 → GCJ-02
│   ├── media/
│   │   └── MediaPhotoSource.kt    # MediaStore 元数据 + EXIF
│   ├── model/Models.kt
│   ├── store/
│   │   ├── PhotoIndexStore.kt     # SQLite 识别索引
│   │   └── JournalStore.kt        # 游记 JSON + 照片副本
│   └── amap/                      # 高德隐私合规
├── ui/
│   ├── home/                      # 首页、城市时间段弹窗、城市选择对话框
│   ├── map/                       # 高德 MapView + 层级圆环
│   ├── period/                    # 时间段照片墙
│   ├── journals/                  # 游记列表/编辑/预览
│   ├── common/
│   └── theme/
└── util/TourDates.kt
```

## 已知限制

- 城市识别基于内置坐标表，不保证覆盖所有乡镇；未覆盖地点可手动改城市。后续可接入高德逆地理编码进一步细化。
- 一张照片的 GPS 缺失时无法上地图；可手动指定城市，但需要该照片本身有坐标（当前 UI 以城市分组为单位修改）。
- 高德 SDK 9.7.0 的 native 库为 4KB 页对齐，Android 15+ 的 16KB 页设备可能需要升级高德 SDK。
- Debug APK 包含多 ABI，体积较大；发布建议使用 App Bundle 或 ABI split。
- 增量识别依赖 `DATE_MODIFIED + SIZE` 判断文件变化；极少数只改 EXIF 元数据但大小/修改时间不变的情况可能不会重新解析。

## 常见问题

### 从详情/游记返回首页，地图会重新加载？

现在首页始终保持在组合中，时间段照片、游记列表、游记编辑、游记预览都是覆盖层页面。返回首页不会重建 MapView，也不会重新拉取瓦片。只有 Activity/进程被系统重建时才会重新初始化地图。

### 地图打开在非洲 / 不是中国？

旧逻辑会根据所有照片自动取景，若相册里有境外照片就会缩放到全球。现在的版本固定以中国为中心，不再自动全球取景。

如果仍然空白，请依次检查：

1. `local.properties` 中 `amap.api.key` 已填写；
2. 高德控制台的包名是 `com.wilin.tourrecord`；
3. 控制台绑定的 SHA1 与 `keystore/debug.keystore` 一致；
4. 修改 Key 后执行过 clean build；
5. 首次地图已同意隐私政策，且网络可用。

### 真机启动报 `ClassNotFoundException: androidx.core.app.CoreComponentFactory`

这通常是覆盖安装 / 增量安装导致的 dex 不完整，不是代码缺少依赖（当前 APK 内已包含该类）。处理方式：

1. 卸载旧应用；
2. `./gradlew clean :app:assembleDebug`；
3. 重新安装最新 APK（或直接用 Android Studio Run）。

### `INSTALL_FAILED_TEST_ONLY`

使用 `adb install -t app-debug.apk`，或直接通过 Android Studio 运行。

### 真机退出地图时崩溃：`SIGABRT` / `Pointer tag ... was truncated` / `libAMapSDK_MAP`

这是 **高德地图 SDK 9.7.0 的 native 库与 Android 16/17 堆指针标记（heap pointer tagging）不兼容**导致的，
崩溃栈通常在最底层：

```text
libc.so (free)
libAMapSDK_MAP_v9_7_0.so (nativeDestroy)
```

不是 Kotlin/Compose 代码的问题。项目已在 `AndroidManifest.xml` 中关闭该应用的 native 堆指针标记：

```xml
<application
    android:allowNativeHeapPointerTagging="false"
    ... />
```

这个设置会降低一点 native 内存安全加固，用于兼容旧版高德 so；当前版本已加入。
如果关闭后仍然出现，下一步可升级到高德 10.x SDK（项目当前使用 9.7.0 是为了兼容 x86_64 模拟器）。

### 日志反复出现 `HighText` / `isHighTextContrastEnabled` / `WRITE_SETTINGS`

这些不是本项目的代码抛出的，也不会导致应用崩溃：

- `HighText` 是 MIUI/部分国产 ROM 的「高对比度文字」功能，通过反射调用隐藏 API
  `AccessibilityManager.isHighTextContrastEnabled`，在该系统版本上方法不存在，
  ROM 自己捕获异常后仍会打印错误日志；
- `WRITE_SETTINGS` 是 ROM 侧写系统设置被系统拒绝；本项目没有声明
  `WRITE_SETTINGS` 权限，也没有调用 `Settings.System.put*`。

只要没有 `FATAL EXCEPTION` / `ANR`，可以忽略。若手机确实闪退，请抓取：

```bash
adb logcat -b crash -d
adb logcat -d | grep -B5 -A40 "FATAL EXCEPTION"
```

并先卸载旧包、clean 后重装最新 APK。

### 地点显示成经纬度 / 没有聚合？

先确认照片本身有 GPS。若坐标附近不在内置城市表中，旧版本会回退显示经纬度并且不合并；现在会：

1. 优先在内置表中匹配（已补充连城县、龙岩等）；
2. 仍匹配不到时，用高德逆地理识别县/市，县/旗/林区/特区直接作为地点名；
3. 识别结果按坐标缓存，后续启动不再重复请求。

如果离线或无 Key 导致逆地理失败，仍会显示坐标；可打开对应时间段的单张照片，点右上角「改城市」手动归入正确城市。

### 城市没有出现在地图上？

- 照片没有 GPS：不会上地图；
- 没有授予「照片和视频的位置信息」权限；
- 地点不在内置城市表中：会显示为坐标点；打开该地点的时间段照片，点开单张照片后「改城市」即可手动归属。

## 第三方与许可

- 高德地图 Android SDK（地图展示，遵循高德开放平台许可与隐私政策）。
- 内置城市坐标表为项目自带的常用目的地近似中心点，仅用于城市归属判断。
#TourRecord
