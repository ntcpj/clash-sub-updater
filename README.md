# Clash 订阅爬取更新器 (Blood + Android APK)

使用 **Blood 语言 (`anomalyco/blood` v0.0.25)** 编写核心抓取、爬取、去重与 Clash/Mihomo YAML 生成引擎，并通过 JNI 封装为原生 **Android App (APK)**，同时附带纯 Blood `pkg/ui` (`NativeActivity`) 界面版本。

## 项目结构

- `workspace.blood`: Blood 工作区配置（锁定 `toolchain: "0.0.25"`）
- `core/`: Blood 核心库 (`clash_sub_core`)
  - `model.blood`: 节点模型 (`Vmess`, `Vless`, `Trojan`, `Shadowsocks`, `Hysteria2`, `Tuic`)、细化类型 `Port`、订阅流量配额 `SubUserInfo`
  - `parser.blood`: `subscription-userinfo` 流量/到期头解析、Clash YAML `proxies:` 解析、Base64/明文分享链接解析、公开网页/GitHub 订阅链接正则爬取、节点去重与重名消歧
  - `fetcher.blood`: 基于 `needs { http.Call, std.tasks.Tasks }` 与 `race` 超时控制的订阅拉取与公开页面二次爬取
  - `clash_gen.blood`: 生成 Mihomo / ClashMetaForAndroid 兼容 `config.yaml`（含 `🚀 节点选择`、`♻️ 自动选择`、`🔰 故障转移`）、原子写入 (`std.sys.Fs.write_atomic`) 与 External Controller 热重载 (`PUT /configs?force=true`)
  - `main.blood`: CLI 入口与 `@export("C")` JNI 导出 (`clash_sub_update_json`, `clash_sub_free_str`)
  - `core_tests.blood`: 基于 `MemFs` 和 `std.Tape` 属性测试的单元测试套件
- `app_ui/`: 纯 Blood `pkg/ui` (`ui.android`) 响应式界面示例
- `android/`: Kotlin + Jetpack Compose (Material 3) + WorkManager 原生 Android 工程，通过 CMake/JNI 调用 `libclash_sub_core.so`
- `scripts/build_android.sh`: 一键测试、交叉编译 Android `.so` 并打包 APK

## 本地构建与运行

1. 安装 Blood v0.0.25 与 Android SDK / NDK（需 Clang 16+ / Android NDK）：
   ```bash
   curl -fsSLO https://github.com/anomalyco/blood/raw/HEAD/tools/install/install.sh && sh install.sh
   export PATH="$HOME/.blood/bin:$PATH"
   ```

2. 运行 Blood 类型检查与测试：
   ```bash
   cd clash-sub-updater
   blood check
   blood test
   ```

3. 交叉编译并打包 Android APK：
   ```bash
   chmod +x scripts/build_android.sh
   ./scripts/build_android.sh
   ```

## 安全与版本说明

- Blood 目前处于早期 `pre-alpha`（v0.0.25），官方提示 `pkg/tls` 尚未经过独立安全审计；若在生产环境对外部 HTTPS 源有严格 TLS 校验要求，建议在 Android 侧通过 OkHttp/系统 TLS 校验证书，或仅在受信任网络环境使用。
