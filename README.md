# 青屿输入法 · Qingyu IME

一款面向 Android 的中英文输入法，支持雾凇全拼、英文 QWERTY 和 TinyASR 本地听写。导入所需资源后，可以断网打字和听写。无需账号，应用没有联网权限，资源下载交给系统浏览器。

**当前测试版 0.1.4**　Android 10+ · ARM64 · 构建号 7

[安装与更新](#安装与更新) · [第一次使用](#第一次使用) · [键盘操作](#键盘操作) · [剪贴板与常用语](#剪贴板与常用语) · [语音听写](#语音听写) · [自行构建](#构建) · [验证记录](VALIDATION.md) · [许可](#许可与分发)

| 中文候选 | 深色键盘 | 颜文字 |
| --- | --- | --- |
| ![雾凇拼音候选](docs/images/zh-candidates.png) | ![键盘深色主题](docs/images/dark.png) | ![颜文字面板](docs/images/kaomoji.png) |

上图由 Android 原生控件在 Robolectric 中渲染。真机兼容性与听写准确率仍待验证，建议先保留现有输入法。

> **剪贴板隐私**　自动记录默认开启。青屿作为默认输入法且服务运行时，即使收起键盘也可能记录复制的文字。普通历史仅在内存中保留 20 条，置顶内容和常用语以明文保存在应用私有目录。可在设置中关闭「自动记录剪贴板」。请勿置顶口令。

## 安装与更新

0.1.4 测试包文件名为 `Qingyu-0.1.4-arm64.apk`。在手机上打开 APK 安装。雾凇词库和 TinyASR 模型需要单独导入。可在 [GitHub Releases](https://github.com/HuangWeiTao-beep/Qingyu-IME/releases) 查看公开版本，[0.1.3 的安装包](https://github.com/HuangWeiTao-beep/Qingyu-IME/releases/download/v0.1.3/Qingyu-0.1.3-arm64.apk) 只包含当时的功能。

- **覆盖安装**　Android 按构建号判断升级顺序。此包使用与早期测试包相同的测试证书，构建号已提高到 7。已经安装构建号 5 或 6 的用户可以尝试直接覆盖安装，不必先卸载。
- **签名冲突**　如果系统拒绝安装，请保留原应用和个人数据，核对包名和证书。自行构建的签名可能不同。
- **校验**　将随附的 `SHA256SUMS.txt` 和安装包放在同一目录，Linux 下运行 `sha256sum -c --ignore-missing SHA256SUMS.txt`。如已安装 Android Build Tools，可用 `apksigner verify --print-certs Qingyu-0.1.4-arm64.apk` 核对证书。测试包证书的 SHA-256 为 `088ac188f2b0900a64ff2a813bb1c28f15da0c7901ac41382b1590160309721c`。

## 第一次使用

1. 打开「青屿输入法」。如果只需要英文和数字，可直接跳到第 5 步。
2. 点「下载 雾凇拼音」让外部浏览器下载 [雾凇官方 ZIP](https://codeload.github.com/iDvel/rime-ice/zip/1b6b7d8f02889df9a7fb17e6597bcb4b3835c8f9)。不要解压、重打包或改用 master 版本。若 GitHub 访问受限，可在电脑上下载后传到手机。
3. 点「导入文件」选原 ZIP，等待出现「雾凇拼音已部署」。初次需要编译词表，请留出约 500 MB 可用空间，保持设置页打开。未导入时可以输入英文、数字和标点。
4. 如需听写，在设置页下载并直接导入 [TinyASR 官方模型](https://huggingface.co/TelegramMessenger/TinyASR/tree/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models) 中的语音检测文件 `silero_vad.onnx.gz`，再按需导入中文 `zh.tzf.gz` 或英文 `en-ru-uk.tzf.gz`，无需解压。仅在准备听写时授权麦克风。
5. 点「在系统中启用青屿」，按系统提示启用，再点「切换输入法」。在普通便签里试打 nihao、wusongpinyin 和 shurufa。若安装后想恢复原输入法，在系统输入法选择器中切回即可。

## 键盘操作

| 操作 | 用法 |
| --- | --- |
| 输入大写 | 点一次 Shift 输入一个大写字母，双击锁定大写，再点解除。 |
| 输入上标符号 | 上滑约 10 dp 可预览，松手输入，滑回取消。上滑到 18 dp 会立即输入一次，无需停顿。 |
| 拼音与英文 | 空格选首词，候选栏右侧箭头展开更多候选。「分词」输入分隔符。拼音未选词时切换英文，保留原字母，例如输入 bug 后切英文得到 bug。 |
| 移动光标 | 左右滑动空格键，或在输入框里点到拼音中间。退格删除光标左侧字母。部分应用不向输入法报告拼音位置。 |
| 连续空格 | 长按约 0.4 秒开始连发，松手停止。有候选时先选首词。 |
| 编辑文字 | 点麦克风右侧的光标图标。点「开始选择」后用方向键扩选。点左右边界键跳到文首或文末，长按跳到行首或行尾。方向键和退格可长按。 |
| 表情与符号 | 点笑脸或「符」，在顶部切换分类，底部可切换颜文字。最近 35 个表情和 18 条颜文字只保留在内存中。上屏后的字形由接收应用决定。 |

## 剪贴板与常用语

| 新建常用语 | 从剪贴板插入草稿 |
| --- | --- |
| ![常用语浮窗](docs/images/phrase-light.png) | ![浮窗内连续粘贴](docs/images/phrase-clips.png) |

- **打开剪贴板**　字母键盘、数字键盘、文字编辑、常用语浮窗下方及面板右下角的双页图标都打开剪贴板。点图标不会插入文字。已经在剪贴板时再点也不会粘贴。
- **连续粘贴**　轻点历史、置顶或常用语中的条目即可插入，面板保持打开。左上角返回上一界面，左下角回字母键盘。文字编辑页中标有「复制」「剪切」「粘贴」的按钮执行对应操作。点「粘贴」可直接插入系统剪贴板里的当前文字。
- **置顶与清空**　点图钉可置顶或取消置顶，最多 10 条。长按条目可管理它。**点右上角扫帚会立即清空全部未置顶历史，不再询问，无法撤销。** 置顶、常用语和 Android 系统剪贴板中的当前内容均会保留。
- **新建常用语**　在「常用语」页点右上角「＋」。拖动浮窗标题可移动窗口，点「保存」后回到列表。长按已有常用语可编辑，长按剪贴记录可转为常用语。浮窗打开时，选中的剪贴记录或常用语只会插入草稿，可连续选取。点返回可继续打字，点「取消」放弃草稿。
- **隐私**　自动记录默认开启。青屿作为默认输入法且服务运行时，即使键盘收起也可能记录复制的文字。在设置中可关闭自动记录，已记录的条目需要单独清理。只记录第一项中的非空白文本，最长 12000 个 UTF-16 单元，不解析 URI。普通历史去重后只在内存中保留 20 条。置顶和常用语在应用私有目录中明文保存。
- **系统限制**　锁屏、隐私输入和带系统敏感标记的内容不自动记录。未标记的口令仍可能被记录。普通输入时打开键盘或剪贴板会检查当前内容，剪贴板打开后 250 毫秒再检查一次。服务被回收或厂商系统限制读取时可能漏记，Android 不提供完整的历史列表。

## 语音听写

在键盘上点麦克风，选择普通话或 English，再点圆形麦克风开始。识别在本机完成，录音时显示音量和计时。点停止或录满 30 秒后，最终结果直接填入当前输入框并返回键盘。可以在输入框中修改，青屿不会自动发送消息。

识别完成前取消、切换输入框或收起键盘会丢弃本次听写。录音不保存为文件。目前需手动切换语言。

## 技术取舍

- 青屿用 Kotlin 实现 Android 的 `InputMethodService`，用原生 View 绘制键盘。键盘使用矢量图标，按键宽度按比例分配。键盘运行在系统输入区，宿主的正文、标题、壁纸、状态栏和底部导航由其他应用或系统控制。无 WebView、广告、账号、分析 SDK 或 INTERNET 权限。下载链接交给外部浏览器。
- Board.kt 与 Face.kt 负责绘制和手势，Keyboard.kt 负责焦点、输入队列和 InputConnection，Core.kt 包含大小写、滑动、输入类型与剪贴逻辑。数字、密码和禁止个性化学习的字段走保守直输路径，禁用语音、候选、预览和剪贴板。工具栏和拼音候选栏共用同一行，按键之间的绘制留白也接受触摸。
- `Tiles.kt` 按类别组织表情和符号。表情面板使用 Noto Color Emoji 2.051 的 216 项子集，授权和归属见 Emoji-OFL.txt。字体已经放入 res/font，普通构建不依赖 Python。仅需重新生成字形时，在 Debian 上安装 fonts-noto-color-emoji 2.051-0+deb13u1 和 fontTools 后执行 `python3 tools/emoji_subset.py`。
- Data.kt 在串行工作线程上校验资源并部署，从未修改的雾凇全拼配置和词库初始化，default.custom.yaml 只注册 rime_ice。使用用户目录保存学习数据。不同步。没有附带 OpenCC 简繁转换表、万象语法模型。卡在第一次部署时可从设置页重新导入原包。
- 中文引擎借用 Trime v3.3.13 的原始 ARM64 原生组件，直接通过固定版本的 librime C API 调用。没有 fork 同文前端。JNI_OnLoad 由本项目单独提供，避免解析同文的 Java 类。正式分发前应改为可审计的独立源码构建并复核传递许可。
- Voice.kt 从前台输入法采集 16 kHz 单声道 PCM，限制未确认音频积压。通过 Android Messenger 送到私有 :voice 进程，TinyASR 的加载、推理、释放均在后台线程执行。只加载一种语言。仅使用官方流式 push/finish 输出，未增加额外润色或整段二次推理。
- 从外部导入的 ZIP 或 .gz 先计算 SHA-256，再按固定清单处理。校验失败不会当作任意 Rime 配置或 Lua 脚本执行。GitHub 若重生成压缩包造成摘要变化，须核对上游和内容，再更新白名单。不能通过关闭校验来安装未知文件。

## 构建

Linux x86_64，JDK 21，Android SDK platform 35、Build Tools 35.0.0，Android NDK r27c，Rust 1.96.0。Gradle Wrapper 固定 8.10.2，AGP 8.7.3，Kotlin 2.0.21。需要 curl、unzip、sha256sum。第三方文件与来源见 app/src/main/assets/notices/ABOUT.txt，源码压缩包不含缓存、密钥、派生二进制或用户数据。

```sh
git clone https://github.com/HuangWeiTao-beep/Qingyu-IME.git
cd Qingyu-IME
export ANDROID_HOME="$HOME/Android/Sdk"
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.2.12479018"
rustup toolchain install 1.96.0
export RUSTUP_TOOLCHAIN=1.96.0
rustup target add aarch64-linux-android
./tools/native.sh
./gradlew :app:assemblePilot :app:testDebugUnitTest
```

首次构建需要联网获取工具依赖和固定校验的同文发布包。tools/native.sh 只提取 librime_jni.so，不提取其词库及其他 APK 资源。TinyASR 的 Rust 源文件、C 头和许可按固定提交保留在 third_party/tinyasr。输出在 app/build/outputs/apk/pilot/。自行构建的签名不同，不能直接覆盖其他密钥签名的版本。不要在未备份个人数据的情况下卸载重装。

tools/voicepack.py 接受含三个上游原始压缩文件的目录和输出文件名。程序内置的整包校验值与脚本按固定顺序生成的 ZIP 对应。单独导入 .gz 不受 ZIP 元数据差异影响。

### 原生组件对应源码

v0.1.4 安装包使用 [Trime v3.3.13 的 ARM64 发布文件](https://github.com/osfans/trime/releases/tag/v3.3.13)内未经修改的 `librime_jni.so`。[提取脚本](tools/native.sh)校验 APK 和动态库的 SHA-256。[Trime JNI 源码和 CMake 构建配置](https://github.com/osfans/trime/tree/b5cad1a49095a3652e9188982de400ca3a653f37/app/src/main/jni)位于提交 `b5cad1a49095a3652e9188982de400ca3a653f37`。如需取得与安装包对应的原生源码，在独立目录执行以下命令。

```sh
git clone --no-checkout https://github.com/osfans/trime.git trime-v3.3.13
cd trime-v3.3.13
git checkout --detach b5cad1a49095a3652e9188982de400ca3a653f37
git submodule update --init --recursive -- app/src/main/jni
```

该提交在 [Git 子模块](https://github.com/osfans/trime/blob/b5cad1a49095a3652e9188982de400ca3a653f37/.gitmodules)中固定了 librime、Lua、octagram、predict 和 Snappy 等组件的版本。[Boost 构建脚本](https://github.com/osfans/trime/blob/b5cad1a49095a3652e9188982de400ca3a653f37/app/src/main/jni/cmake/Boost.cmake)指定了 [Boost 1.92.0 源码包](https://github.com/boostorg/boost/releases/download/boost-1.92.0/boost-1.92.0-cmake.tar.xz)及校验值。青屿自己的 [JNI 桥](app/src/main/cpp)和 [TinyASR 源码](third_party/tinyasr)随本仓库提供。

## 测试边界

默认测试在 Robolectric API 35 和 JVM 上运行。NativeTest 为额外的 Linux JNI 集成测试，未传参数时跳过。需要用本地 librime、librime-lua 和 JDK JNI 头编译 bridge.c 为 libqingyu.so，提供 -Dqingyu.native=宿主库目录 -Dqingyu.pack=雾凇原始ZIP绝对路径。将 Qingyu-voice.zip 放在同一目录可一并验证。用 -Dqingyu.testRoot=现有目录 输出原生控件渲染图。tools/host/smoke.sh 用 LIB 指定宿主库目录，TINYLIB 指定宿主 TinyASR 静态库，依次传入雾凇目录、一次性已部署的用户目录、合成语音资源目录。该目录需含解压后的三个模型和 16 kHz 单声道有符号小端 16 位 zh.s16、en.s16。

请先在 ARM64 手机上核验安装、启用、原生库加载、首部署时间、断网中英输入、长句候选、跨应用切换和隐私输入。测试拒绝录音、锁屏、来电、语音服务退出、低内存及温升，再决定是否日用。桌面测试不能证明 Android 真机性能和权限行为。

## 许可与分发

本项目自有代码采用 **GNU General Public License v3.0 only**（SPDX `GPL-3.0-only`），详见 [COPYING](COPYING)。第三方代码、字体和构建工具保留各自的许可及版权声明。

| 组件 | 来源与许可 |
| --- | --- |
| 语音推理代码 | [TinyASR](https://github.com/dkaraush/tinyasr/tree/c2e03f26442ab2e4b9e14c3919a85eede2f86d84) · [Apache-2.0](third_party/tinyasr/LICENSE) |
| 拼音接口头文件 | [librime](https://github.com/rime/librime) · [BSD](app/src/main/assets/notices/rime.LICENSE) |
| 表情字体子集 | Noto Color Emoji 2.051 · [SIL OFL 1.1](app/src/main/assets/notices/Emoji-OFL.txt) |
| 构建工具 | Gradle Wrapper 8.10.2 · [Apache-2.0](https://github.com/gradle/gradle/blob/v8.10.2/LICENSE) |

[第三方归属及上游版本](app/src/main/assets/notices/ABOUT.txt)列出了构建时获取的 Trime 原生组件及相关依赖。若自行分发包含原生组件的 APK，请先核对各组件的再分发条件，保留必要的声明，并按适用许可证提供对应源码和构建材料。雾凇词库及语音模型由使用者从上游另行获取，各自的许可单独适用。
