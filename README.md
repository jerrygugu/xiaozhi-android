# 小智AI助手 - Android原生客户端

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Platform-Android-green.svg)](https://www.android.com/)
[![Kotlin](https://img.shields.io/badge/Language-Kotlin-purple.svg)](https://kotlinlang.org/)
[![API](https://img.shields.io/badge/API-24%2B-brightgreen.svg)](https://android-arsenal.com/api?level=24)

一个基于Kotlin和Jetpack Compose开发的小智AI助手Android原生客户端，支持实时语音交互和完整的设备激活流程。

[English](README_EN.md) | 简体中文

## 🔗 关于小智AI

本项目是基于 [小智AI](https://xiaozhi.me) 服务的**第三方Android客户端**实现。

- **官方项目**: [xiaozhi-esp32](https://github.com/78/xiaozhi-esp32) (MIT License)
- **官方服务**: [xiaozhi.me](https://xiaozhi.me)
- **通信协议**: 遵循小智AI的WebSocket通信协议

### 项目说明

- 本项目是**独立开发**的第三方客户端，代码完全开源
- 使用小智AI的开放通信协议（基于MIT许可）
- 连接到官方 xiaozhi.me 服务器进行AI语音交互
- 感谢小智AI团队提供的优秀开源生态和服务支持
- 本项目与小智AI官方团队无直接隶属关系

## ✨ 功能特点

### 🎯 核心功能
- ✅ **实时语音交互** - 支持按住说话和持续对话两种模式
- ✅ **文字消息** - 完整的文字输入和显示
- ✅ **设备激活** - 完整的v2协议激活流程（HMAC-SHA256签名验证）
- ✅ **自动重连** - 网络断开自动重连机制
- ✅ **消息历史** - 完整的对话历史记录

### 🔐 安全特性
- 🔒 **设备指纹** - 基于设备信息生成唯一标识
- 🔐 **HMAC认证** - 使用HMAC-SHA256签名验证
- 💾 **本地存储** - 激活状态安全持久化
- 🛡️ **协议安全** - WebSocket Secure (WSS) 加密通信

### 🎨 界面设计
- 🎨 **Material Design 3** - 现代化的UI设计
- 🚀 **Jetpack Compose** - 声明式UI开发
- 🌈 **流畅动画** - 丰富的交互动画效果
- 📱 **响应式布局** - 适配不同屏幕尺寸

## 📸 应用截图

_开发中，即将添加_

## 🚀 快速开始

### 环境要求

- Android Studio Hedgehog (2023.1.1) 或更高版本
- Android SDK 24+ (Android 7.0+)
- JDK 17
- Gradle 8.2.0+

### 安装步骤

1. **克隆仓库**
```bash
git clone https://github.com/Kimi-Lou/xiaozhi-android.git
cd xiaozhi-android
```

2. **打开项目**
- 使用Android Studio打开项目
- 等待Gradle同步完成

3. **运行应用**
```bash
# 安装调试版本
./gradlew installDebug

# 或直接在Android Studio中点击运行按钮
```

## 📱 使用说明

### 首次使用

1. **配置服务器** - 点击设置⚙️，输入服务器地址（默认：`wss://ws.xiaozhi.ai`）
2. **连接服务器** - 点击连接按钮🔄
3. **设备激活**（首次）：
   - 应用显示验证码
   - 访问 [xiaozhi.me](https://xiaozhi.me) 添加设备
   - 输入验证码完成激活

### 交互方式

| 方式 | 操作 | 说明 |
|-----|------|------|
| 按住说话 | 长按🎤按钮 | 适合短对话 |
| 持续对话 | 点击▶️按钮 | 自动多轮对话 |
| 文字输入 | 点击✏️图标 | 输入文字消息 |

## 🏗️ 技术架构

### 核心技术栈

- **Kotlin** - 现代化Android开发语言
- **Jetpack Compose** - 声明式UI框架
- **Coroutines & Flow** - 异步编程和响应式数据流
- **ViewModel** - 生命周期感知的状态管理
- **OkHttp** - WebSocket客户端
- **Material 3** - 设计系统

### 项目结构

```
xiaozhi-android/
├── app/
│   ├── src/main/kotlin/com/xiaozhi/simple/
│   │   ├── MainActivity.kt              # 主Activity
│   │   ├── model/                       # 数据模型
│   │   │   ├── Message.kt
│   │   │   ├── ConnectionState.kt
│   │   │   └── XiaozhiConfig.kt
│   │   ├── service/                     # 业务服务层
│   │   │   ├── WebSocketService.kt     # WebSocket连接
│   │   │   ├── AudioService.kt         # 音频处理
│   │   │   ├── DeviceFingerprint.kt    # 设备指纹
│   │   │   └── ActivationService.kt    # 激活服务
│   │   ├── viewmodel/                   # ViewModel层
│   │   │   └── MainViewModel.kt
│   │   └── ui/                          # UI层
│   │       ├── theme/                   # 主题
│   │       ├── components/              # 可复用组件
│   │       └── screen/                  # 页面
│   └── build.gradle.kts
├── build.gradle.kts
├── settings.gradle.kts
├── LICENSE
└── README.md
```

### 架构图

```
┌─────────────────────────────────┐
│      UI Layer (Compose)         │
│   MainScreen, Components        │
└────────────┬────────────────────┘
             │ StateFlow
┌────────────▼────────────────────┐
│      ViewModel Layer             │
│      MainViewModel               │
└────────────┬────────────────────┘
             │ Service Calls
┌────────────▼────────────────────┐
│      Service Layer               │
│  WebSocket, Audio, Activation   │
└────────────┬────────────────────┘
             │
┌────────────▼────────────────────┐
│      Data Layer                  │
│  SharedPreferences, Network     │
└─────────────────────────────────┘
```

## 🔧 开发指南

### 构建配置

```bash
# 调试版本
./gradlew assembleDebug

# 发布版本（需要签名）
./gradlew assembleRelease

# 运行测试
./gradlew test

# 代码检查
./gradlew lint
```

### 签名配置

创建 `keystore.properties` 文件（不要提交到Git）：

```properties
storePassword=your_store_password
keyPassword=your_key_password
keyAlias=your_key_alias
storeFile=path/to/your/keystore.jks
```

## 🤝 贡献指南

我们欢迎所有形式的贡献！请查看 [CONTRIBUTING.md](CONTRIBUTING.md) 了解详情。

### 如何贡献

1. Fork 本仓库
2. 创建特性分支 (`git checkout -b feature/AmazingFeature`)
3. 提交更改 (`git commit -m 'Add some AmazingFeature'`)
4. 推送到分支 (`git push origin feature/AmazingFeature`)
5. 开启 Pull Request

## 📄 许可证

本项目采用 MIT 许可证 - 查看 [LICENSE](LICENSE) 文件了解详情。

## ⚠️ 免责声明

本项目仅供学习和研究使用，不提供任何形式的保证。

- 本软件按"原样"提供，不承担任何明示或暗示的担保责任
- 本项目是基于小智AI（xiaozhi.me）服务的**第三方客户端**
- 使用本软件所产生的任何直接或间接后果由用户自行承担
- 请遵守小智AI服务条款和当地法律法规
- 不要将本项目用于任何非法用途
- **本项目与小智AI官方无直接关联，仅为独立开发的开源客户端实现**

如果您不同意以上条款，请勿使用本软件。

## 📦 依赖库

| 库名 | 版本 | 用途 |
|-----|------|------|
| [Jetpack Compose BOM](https://developer.android.com/jetpack/compose) | 2024.01.00 | 声明式UI框架 |
| [Material 3](https://m3.material.io/) | - | Material Design 3 组件 |
| [OkHttp](https://square.github.io/okhttp/) | 4.12.0 | WebSocket 通信 |
| [Kotlin Coroutines](https://kotlinlang.org/docs/coroutines-overview.html) | 1.7.3 | 异步编程 |
| [Gson](https://github.com/google/gson) | 2.10.1 | JSON 解析 |
| [DataStore](https://developer.android.com/topic/libraries/architecture/datastore) | 1.0.0 | 本地数据存储 |
| [Accompanist Permissions](https://google.github.io/accompanist/permissions/) | 0.34.0 | 权限管理 |
| [Opus Codec](https://opus-codec.org/) | 1.0.3 | 音频编解码 |
| [Oboe](https://github.com/google/oboe) | 1.8.0 | 低延迟音频 |

## 🙏 致谢

感谢以下开源项目和服务：

- **[小智AI](https://xiaozhi.me)** - 提供优秀的AI语音交互服务
- **[xiaozhi-esp32](https://github.com/78/xiaozhi-esp32)** - 开源通信协议与生态参考
- [Material Design](https://m3.material.io/) - UI设计规范
- [Jetpack Compose](https://developer.android.com/jetpack/compose) - UI框架
- [Kotlin](https://kotlinlang.org/) - 编程语言
- [OkHttp](https://square.github.io/okhttp/) - 网络通信库
- [Oboe](https://github.com/google/oboe) - 低延迟音频库

### 相关项目

其他使用小智AI协议的开源客户端：

- [xiaozhi-esp32](https://github.com/78/xiaozhi-esp32) - ESP32硬件客户端（官方）
- [py-xiaozhi](https://github.com/huangjunsen0406/py-xiaozhi) - Python客户端
- [xiaozhi-linux](http://github.com/100askTeam/xiaozhi-linux) - Linux客户端

## 📞 联系方式

- 提交Issue: [GitHub Issues](https://github.com/Kimi-Lou/xiaozhi-android/issues)
- 讨论区: [GitHub Discussions](https://github.com/Kimi-Lou/xiaozhi-android/discussions)
- QQ: 1513712845
- 邮箱: 1513712845@qq.com

### QQ交流群

<img src="ss.jpg" width="200" alt="QQ交流群二维码">

## 🗺️ 路线图

- [ ] 支持Opus音频编解码
- [ ] 添加更多语音模式
- [ ] 支持多语言
- [ ] 添加语音唤醒功能
- [ ] 支持主题自定义
- [ ] 添加小部件(Widget)

## ⭐ Star历史

[![Star History Chart](https://api.star-history.com/svg?repos=Kimi-Lou/xiaozhi-android&type=Date)](https://star-history.com/#Kimi-Lou/xiaozhi-android&Date)

---

如果这个项目对你有帮助，请给一个 ⭐️ Star！
