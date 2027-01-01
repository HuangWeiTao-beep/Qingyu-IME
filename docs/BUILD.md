# 构建青屿输入法

Linux x86_64，JDK 21，Android SDK platform 35、Build Tools 35.0.0，Android NDK r27c，Rust 1.96.0。Gradle Wrapper 固定 8.10.2，AGP 8.7.3，Kotlin 2.0.21。需要 curl、unzip、sha256sum。

```sh
git clone --branch v0.1.4 https://github.com/HuangWeiTao-beep/Qingyu-IME.git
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

## 原生组件对应源码

v0.1.4 安装包使用 [Trime v3.3.13 的 ARM64 发布文件](https://github.com/osfans/trime/releases/tag/v3.3.13)内未经修改的 `librime_jni.so`。[提取脚本](../tools/native.sh)校验 APK 和动态库的 SHA-256。[Trime JNI 源码和 CMake 构建配置](https://github.com/osfans/trime/tree/b5cad1a49095a3652e9188982de400ca3a653f37/app/src/main/jni)位于提交 `b5cad1a49095a3652e9188982de400ca3a653f37`。如需取得与安装包对应的原生源码，在独立目录执行以下命令。

```sh
git clone --no-checkout https://github.com/osfans/trime.git trime-v3.3.13
cd trime-v3.3.13
git checkout --detach b5cad1a49095a3652e9188982de400ca3a653f37
git submodule update --init --recursive -- app/src/main/jni
```

该提交在 [Git 子模块](https://github.com/osfans/trime/blob/b5cad1a49095a3652e9188982de400ca3a653f37/.gitmodules)中固定了 librime、Lua、octagram、predict 和 Snappy 等组件的版本。[Boost 构建脚本](https://github.com/osfans/trime/blob/b5cad1a49095a3652e9188982de400ca3a653f37/app/src/main/jni/cmake/Boost.cmake)指定了 [Boost 1.92.0 源码包](https://github.com/boostorg/boost/releases/download/boost-1.92.0/boost-1.92.0-cmake.tar.xz)及校验值。青屿自己的 [JNI 桥](../app/src/main/cpp)和 [TinyASR 源码](../third_party/tinyasr)随本仓库提供。

## 许可与分发

本项目自有代码采用 **GNU General Public License v3.0 only**（SPDX `GPL-3.0-only`），详见 [COPYING](../COPYING)。第三方代码、字体和构建工具保留各自的许可及版权声明。

| 组件 | 来源与许可 |
| --- | --- |
| 语音推理代码 | [TinyASR](https://github.com/dkaraush/tinyasr/tree/c2e03f26442ab2e4b9e14c3919a85eede2f86d84) · [Apache-2.0](../third_party/tinyasr/LICENSE) |
| 拼音接口头文件 | [librime](https://github.com/rime/librime) · [BSD](../app/src/main/assets/notices/rime.LICENSE) |
| 表情字体子集 | Noto Color Emoji 2.051 · [SIL OFL 1.1](../app/src/main/assets/notices/Emoji-OFL.txt) |
| 构建工具 | Gradle Wrapper 8.10.2 · [Apache-2.0](https://github.com/gradle/gradle/blob/v8.10.2/LICENSE) |

[第三方归属及上游版本](../app/src/main/assets/notices/ABOUT.txt)列出了构建时获取的 Trime 原生组件及相关依赖。若自行分发包含原生组件的 APK，请先核对各组件的再分发条件，保留必要的声明，并按适用许可证提供对应源码和构建材料。雾凇词库及语音模型由使用者从上游另行获取，各自的许可单独适用。
