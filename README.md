# 青屿输入法 · Qingyu IME

Android 中英文输入法，支持雾凇全键和九键拼音、英文 QWERTY 和 TinyASR 离线听写。无广告，无需账号。

**Android 10+ · ARM64**　[下载 v0.1.5-preview3 测试版 APK](https://github.com/HuangWeiTao-beep/Qingyu-IME/releases/download/v0.1.5-preview3/Qingyu-0.1.5-preview3-arm64.apk) · [更新说明](https://github.com/HuangWeiTao-beep/Qingyu-IME/releases/tag/v0.1.5-preview3) · [SHA-256](https://github.com/HuangWeiTao-beep/Qingyu-IME/releases/download/v0.1.5-preview3/SHA256SUMS.txt)

| 中文候选 | 深色键盘 | 颜文字 |
| --- | --- | --- |
| ![中文候选](docs/images/zh-candidates.png) | ![深色键盘](docs/images/dark.png) | ![颜文字](docs/images/kaomoji.png) |

## 第一次使用

1. 安装 APK，打开「青屿输入法」，按首页提示在系统中启用青屿，回到首页切换到青屿。英文和数字可直接输入。
2. 在「离线资源」中按需下载下表中的文件。下载会打开浏览器。
3. 回到青屿的「离线资源」，从本地导入下载的原文件（可多选），**无需解压**。首次导入雾凇拼音请预留约 500 MB 空间。

| 功能 | 需要导入的文件 |
| --- | --- |
| 中文拼音 | [雾凇拼音 ZIP](https://codeload.github.com/iDvel/rime-ice/zip/1b6b7d8f02889df9a7fb17e6597bcb4b3835c8f9) |
| 离线听写 | [语音检测](https://huggingface.co/TelegramMessenger/TinyASR/resolve/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models/silero_vad.onnx.gz) + [中文](https://huggingface.co/TelegramMessenger/TinyASR/resolve/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models/zh.tzf.gz)或[英文](https://huggingface.co/TelegramMessenger/TinyASR/resolve/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models/en-ru-uk.tzf.gz)（可同时导入两种语言） |

## 个性化设置

- 在「外观与布局」切换主题、调整键盘高度和按键圆角。点预览键盘可试输入。
- 在「键盘与输入」选择全键或九键拼音、默认语言，调整上滑、大写锁定、空格键手势和按键反馈。
- 在「个人词库」添加词条和对应的小写字母简码。例如给「青屿」设置 `qingyu`，导入雾凇拼音后就能用这个简码调出词条。

<p align="center">
  <a href="docs/images/settings-home.png"><img src="docs/images/settings-home.png" alt="青屿输入法设置首页" width="280"></a>
</p>

## 键盘操作

| 操作 | 用法 |
| --- | --- |
| 拼音选词 | 空格选首词，点候选栏右侧箭头展开。选词前切到英文可保留原字母。 |
| 切换拼音布局 | 点键盘左上角的设置图标，进入「键盘与输入」，在「中文键盘」中选择「全键拼音」或「九键拼音」。返回输入框后生效。旧版首次启用九键时需等待索引生成，无需重新导入。 |
| 九键拼音 | 输入 `64426`，可直接选「你好」，也可在左侧依次选 `ni`、`hao` 或逐个选字母。上滑输入数字，点「分词」分隔音节。 |
| 九键滑选 | 按住字母键左右滑动，松手指定拼音字母。以 GHI 为例，左滑选 `g`，右滑选 `i`，滑回起点选 `h`。继续轻点 2、6 即可选「好」。下滑可取消。 |
| 九键重选 | 点候选栏的拼音标签重选该段。刚从左侧选错时，按退格撤销这次选择。点「重输」清空当前拼音。 |
| 修改拼音 | 点到拼音中间，或左右滑动空格移动光标。退格删除光标左侧的字母。 |
| 大写 | 点一次 Shift 让下一个字母大写。输入字母前再点一次锁定大写，第三次解除。两次点按没有时间限制。 |
| 数字九宫格 | 点「123」打开，0 在底部中间。点「ABC」返回原键盘。 |
| 上滑符号 | 轻轻上滑预览按键上方的符号，继续上滑直接输入。 |
| 连续空格 | 长按空格连发，松手停止。 |
| 文字编辑 | 点麦克风右侧的光标图标，点「开始选择」后用方向键选中文字。 |
| 听写 | 授权麦克风后，点麦克风选择语言，再点一次开始。停止或录满 30 秒后，文字填入输入框，可修改后再发送。 |

## 剪贴板与常用语

点双页图标打开剪贴板，点词条粘贴，面板保持打开。点图钉置顶。**点扫帚会立即清空未置顶历史，无法撤销。** 置顶、常用语和系统剪贴板中的内容不受影响。

在「常用语」点「＋」新建，长按已有条目可编辑。直接在键盘顶部编辑，点剪贴板词条会插入草稿。点「保存」写入常用语，点「取消」放弃修改。

## 隐私

青屿没有联网权限。输入和听写均在本机处理，录音不保存为文件。

**自动记录剪贴板默认开启**，收起键盘后也可能记录复制的文字，可在设置中关闭。最近 20 条记录仅保存在内存中。置顶内容和常用语以明文保存在应用私有目录，请勿存放密码等敏感信息。

## 开源许可

青屿自有代码采用 [GPL-3.0-only](COPYING)。[构建与原生组件源码](docs/BUILD.md) · [第三方声明](app/src/main/assets/notices/ABOUT.txt)
