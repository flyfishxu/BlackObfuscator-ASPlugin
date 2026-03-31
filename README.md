# DEX 控制流混淆插件版 · BlackObfuscator-ASPlugin

**[English Version](README_EN.md)**

本项目为 [BlackObfuscator](https://github.com/CodingGay/BlackObfuscator) 的 Android Studio/Gradle 插件版。  
当前版本已针对 `AGP 8 + R8(minifyEnabled=true)` 场景做稳定化改造，执行阶段固定为 **R8 后处理 Dex**。

## 版本基线
- AGP: `8.0+`
- JDK: `17+`（推荐使用 Android Studio 自带 JBR）
- Gradle: `8.2+`

## 插件能力
- 基于 Android Components API 注册任务，避免旧任务名 `doLast` 注入方式
- 每个 variant 仅执行一次混淆任务（`blackObfuscate<Variant>Dex`）
- `@CacheableTask` + Worker API（进程隔离）提升稳定性并避免 ASM 类加载冲突
- 支持 configuration cache / build cache
- 输出 JSON 报告（默认路径：`build/reports/blackobfuscator/<variant>.json`）

## 使用方式

### 1) repositories / plugin
```gradle
pluginManagement {
    repositories {
        mavenLocal() // 若使用本地 SNAPSHOT 引擎，必须加
        google()
        mavenCentral()
        gradlePluginPortal()
        maven { url 'https://jitpack.io' }
    }
}
```

```gradle
plugins {
    id 'com.android.application'
    id 'top.niunaijun.blackobfuscator'
}
```

### 2) 插件配置 DSL
```gradle
BlackObfuscator {
    enabled true
    depth 2
    obfClass = ["com.yourapp.feature", "com.yourapp.core"]
    blackClass = ["com.yourapp.safe"]

    // 新增可选项
    seed = 20260331L
    enableKeyRotation = true
    rotationKey = "2026Q2-release"
    rotationScope = "variant"
    failOnError = true
    maxMethodInsns = 8000
    reportFile = "build/reports/blackobfuscator/release.json"
}
```

字段说明：
- `enabled`: 是否启用
- `depth`: 混淆深度
- `obfClass`: 需要混淆的包/类前缀
- `blackClass`: 黑名单（不混淆）包/类前缀
- `seed`: 固定随机种子（可复现）
- `enableKeyRotation`: 是否启用密钥轮换（默认 `false`）
- `rotationKey`: 轮换密钥（建议每个发布周期变更）
- `rotationScope`: 轮换作用域标签（默认 `variant`，会和 variant 名一起参与 seed 派生）
- `failOnError`: 失败策略（默认 `true`，fail-fast）
- `maxMethodInsns`: 方法指令阈值（超阈值自动跳过）
- `reportFile`: 报告输出路径（相对 app module）

## 本地联调（推荐）

如果你在本地同时开发 `BlackObfuscator` 引擎仓和本插件仓：

1. 在引擎仓发布到本地 Maven
```bash
./gradlew publishToMavenLocal -x test
```

2. 在本仓 `gradle.properties` 中指定版本
```properties
blackObfuscatorEngineVersion=2.4.0-SNAPSHOT
```

3. 构建验证
```bash
./gradlew :app:assembleRelease
./gradlew :app:assembleDebug
```

## 常见问题
- `Could not find dex-tools:2.4.0-SNAPSHOT`  
  原因：`pluginManagement.repositories` 未包含 `mavenLocal()`。
- `minify + 插件直接崩溃`  
  当前版本已通过 Worker 进程隔离规避 ASM 类加载冲突。
- 规则无效或混淆范围异常  
  请优先检查 `obfClass/blackClass` 前缀是否正确，并查看 JSON 报告中的 `skippedReasons/failures`。

## License

> ```
> Copyright 2021 Milk
>
> Licensed under the Apache License, Version 2.0 (the "License");
> you may not use this file except in compliance with the License.
> You may obtain a copy of the License at
>
>    http://www.apache.org/licenses/LICENSE-2.0
>
> Unless required by applicable law or agreed to in writing, software
> distributed under the License is distributed on an "AS IS" BASIS,
> WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
> See the License for the specific language governing permissions and
> limitations under the License.
> ```
