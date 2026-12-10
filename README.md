# PuzzleAppLock

面向 Windows 和 Android 的轻量级本地图片验证应用锁。仓库作为公开测试版源码及安装包更新源；最终商品名称待定。

## 已确认的产品规则

素材分两类，不设额外的正确答案标记：

| 分类 | 导入 | 使用 | 答案 |
| --- | --- | --- | --- |
| 人像 | 整图 | 自动均分为 3×3 的九个图块，同一原图保留共同编号 | 正确 |
| 小物 | 整图 | 每张占一格，不切割 | 干扰 |

每轮随机选择一张完整人像（例如 A 或 B，不混合原图），保留原图九宫格位置，随机选择其中三格或两格替换为不同小物，其余六块或七块人像碎片不打乱。只选中全部人像碎片才能通过，误选小物或漏选均失败。仅有两张小物时固定七个人像碎片；至少一张完整人像与两张小物才能出题。旧固定素材不再参与出题，保留原文件但移除入口。失败重新出题。

开发阶段支持整图导入和验证预览。商品版本可在构建时内置素材，并彻底移除素材导入入口；不同主题复用同一套代码。内置素材并不等于无法被提取或修改，不能承诺绝对防篡改。

## 锁定范围（两端一致）

买家在应用内查看、搜索并勾选希望锁定的应用，默认不锁定任何应用；取消勾选立即解除该应用的保护。商品版仍保留此功能，素材管理与锁定范围设置相互独立。仅对用户选定的应用触发验证，不自动纳入系统设置、安装器、桌面或本应用；保留退出和恢复方式。Windows 按应用身份（桌面程序路径或适当的打包应用标识）识别，Android 按包名识别，不依赖显示名称。具体应用识别范围及重新锁定时机待实测及确认。

## 开发原则

- 轻量优先，本地运行，无账号、网络服务或 AI 依赖。
- 优先复用系统组件和成熟开源实现；不为简单功能增加多层抽象或重复实现。
- 商品发行前审查所有第三方许可证、素材授权，保留应有的版权声明；不默认采用与闭源发行不兼容的代码。
- 普通用户权限、用户主动配置锁定范围；保留退出和恢复能力，不结束目标应用、不禁用任务管理器、不修改系统安全策略。
- 普通权限的前台窗口拦截不是系统级强制访问控制；不承诺不可绕过。
- 以实测结果评估安装体积、启动耗时、后台内存和 CPU，占用目标不视为已达成。

## 技术候选

优先验证 C# + WPF + .NET Framework 4.8，使用 Windows 已有运行时，避免打包浏览器引擎。具体版本及最低系统要求在实机验证后确认。

| 功能 | 候选 |
| --- | --- |
| 前台窗口事件 | [Windows SetWinEventHook](https://learn.microsoft.com/zh-cn/windows/win32/api/winuser/nf-winuser-setwineventhook)，仅监听必要的前台事件 |
| 开源参考 | [PowerToys Always On Top](https://github.com/microsoft/PowerToys/tree/main/src/modules/alwaysontop)、[WinEventHook](https://github.com/OpenByteDev/WinEventHook)（源码项目声明 net45/netstandard2.0 等目标框架，Unlicense，无外部 PackageReference；首选验证 0.3.6 与 WPF/.NET Framework 4.8 的兼容性。该库发布较早，不宣称持续维护。） |
| 图片切割 | [WPF CroppedBitmap](https://learn.microsoft.com/zh-cn/dotnet/desktop/wpf/graphics-multimedia/imaging-overview) |
| 九宫格布局 | [WPF UniformGrid](https://learn.microsoft.com/en-us/dotnet/api/system.windows.controls.primitives.uniformgrid?view=netframework-4.8) |
| 随机抽取与判定 | .NET 标准库，按素材类别和图块 ID 判定，不做图像识别 |
| 系统托盘 | Windows Forms NotifyIcon |
| 商品素材 | 构建时内置资源；开发工具与商品运行时尽量分离 |

### Android 技术路线

优先验证 Kotlin + Android 原生 View/XML（GridLayout、ImageView、Bitmap.createBitmap、SharedPreferences），不为九宫格引入 Flutter/WebView 或大型跨平台运行时。Android 版本下限暂未确定。

- 首选复用 [iammert/AppLocker](https://github.com/iammert/AppLocker)（Apache-2.0）的应用枚举、UsageStatsManager 增量前台事件查询、前台服务及悬浮窗口模块；只使用应用使用情况访问与显示在其他应用上层等必要权限。Android 14+ 前台服务 specialUse 及可见状态提示按平台要求处理。该项目原本使用 RxJava、Dagger、Room，且包含保险箱、浏览器等额外功能；只移植所需逻辑，不整体引入。源码前台查询默认每 100ms 轮询，熄屏停止监听，权限检查间隔 5 秒；轮询耗电与延迟需实测。原项目主动重启服务和默认锁定安装器的行为不移植。应用枚举复用 MAIN/LAUNCHER queries，不默认申请 QUERY_ALL_PACKAGES。
- 若上述方案实机表现不满足要求，再评估事件驱动的 [chamalkalakshan/App-Locker](https://github.com/chamalkalakshan/App-Locker)（MIT）。其 AccessibilityService 配置禁用读取窗口内容及手势，但代码另有防篡改包列表，且部分窗口转换依赖最近包名，不能整套照搬。仅评估前台事件机制，排除防卸载、防权限撤销及系统设置拦截。无障碍授权属于敏感权限，侧载可能触发系统或 Play Protect 提示。不默认启用两种后台链路。
- [aload0/AppLock](https://github.com/aload0/AppLock)（MIT，已于 2026-10-16 归档）作为参考而非基础工程；其无障碍配置允许读取窗口内容、包含防卸载及 Shizuku 路线，不符合本项目最小权限目标。
- 开发、出售两端共享素材分类、素材清单格式、验证规则及测试用例；平台原生 UI 和系统监听分别实现，不为共享少量代码引入跨平台引擎。开发者构建工具可统一切图、打包素材。

已静态检查上述候选的关键源文件和许可证元数据，尚未引入第三方代码或依赖，尚未编译或进行 Windows/Android 真机测试。复用时固定上游版本，记录来源路径、许可证、修改内容，核查实际依赖的许可证。

## 第一阶段验收

1. 验证普通权限下能识别指定应用进入前台，显示验证窗口，并在用户取消时允许返回其他应用；确认任务管理器及退出方式仍可用。
2. 验证九宫格整图切割、随机替换位置、保留人像原位、严格判定（漏选和误选均失败）；用占位素材测试。
3. 明确通过后的授权有效期及再次锁定时机，测试多窗口、切换应用、最小化、全屏和多显示器场景。
4. 在 Windows 和 Android 实机测试应用选择范围、授权撤销、后台存活、锁屏、分屏/多显示器、拦截延迟及资源占用；确认未勾选的应用不受影响，再进行界面设计和商品构建配置。

## 0.1.0 测试版源码

- windows/：WPF 桌面测试端（x64），WinEventHook 0.3.6；选择运行中的应用或手动添加 EXE，托盘可暂停/退出。
- android/：Kotlin 原生测试端（Android 8+，目标 API 35），从系统启动器应用列表勾选，使用情况访问及悬浮窗授权后手动开启后台服务。
- shared/：实际共享的 C 出题、判定和切割边界核心；平台仅做薄绑定和原生图片/UI 处理。测试版每题仅六或七个正确项。
- 测试版导入、预览、清空素材；暂未实现单张管理、内置主题打包、自动启动或精细重新锁定设置。通过后暂按当前前台应用会话授权，离开再验证。Windows 暂仅支持普通桌面 EXE，不承诺 UWP、提权窗口或全屏/多屏覆盖；Android 暂未实测国产系统保活。
- GitHub Actions 构建 Windows EXE 安装包和 Android debug APK，成功后分别发布到本仓库 Releases（测试预发行版），不上传 Actions Artifacts；关闭 Gradle Actions 缓存写入。当前代码未经过真机验证；在构建结果出来前不宣称可安装运行。

## Windows 安装与卸载

仅发布 NSIS 中文 EXE 安装包，不提供 ZIP 免安装版。当前用户安装（无需管理员权限），默认安装在 LocalAppData 的 Programs/PuzzleAppLock，支持选择路径、桌面与开始菜单入口、Windows 应用列表卸载。卸载前需通过托盘退出程序，卸载向导默认保留素材和设置，用户可主动选择清除。使用 NSIS 3.12 + Modern UI 2 标准向导，不引入运行时依赖。CI 在发布前进行静默安装和卸载冒烟测试。安装包暂未代码签名。

## 测试版应用内更新

参考冒险者公会当前 flutter-client 的 lib/core/update 下的 updater、coordinator 和 manifest：以构建号判断更新、识别测试渠道、下载进度、大小及 SHA-256 校验、原生安装。两端使用相同发布标签协议：test-<platform>-b<build>-r<run_id>，构建号由 GitHub Actions run_number 注入 Android versionCode 和 Windows assembly version。仅匹配当前平台的新构建及精确安装包名；使用 GitHub release asset 的 size/digest。原先不含 build 的发布标签不参与更新。暂不复制 Flutter 的 ZIP 覆盖脚本：Windows 继续通过 NSIS 安装向导，退出自身后覆盖原安装目录；Android 使用 FileProvider 和系统安装器，先验证包名、版本和签名。

更新源直接使用本仓库公开 GitHub Releases，无需登录或令牌。正常检查读取 update-manifest 分支的 latest.json（raw.githubusercontent.com），静态清单不可用时才回退 GitHub Releases API。两端安装包均成功发布后，CI 自动根据 Release 资产的实际大小和 SHA-256 更新同一份清单，旧构建重跑不得覆盖较新的清单。安装包从同仓库固定 release 标签和文件名下载，不再设置单独分发仓库。禁止将签名密钥、商业素材、令牌提交到公开仓库。更新卡片参考冒险者公会的页面内状态布局、首次打开自动检查、当前/最新版本、动态操作按钮、下载进度及持久化断点；Android 在返回安装授权后自动打开安装器，Windows 保留 NSIS 安装流程。无定时轮询。未提供 Windows 安装包代码签名。

Android 固定测试签名是覆盖安装的前提：在仓库 Actions secrets 设置 PUZZLE_TEST_KEYSTORE_BASE64（PKCS12，别名 puzzle-test）和 PUZZLE_TEST_KEY_PASSWORD。CI 必须使用固定签名；缺少密钥或签名指纹与 android/test-signing.sha256 不符时停止安卓构建及发布。发布前使用 apksigner 核验实际 APK。签名密钥不提交仓库，必须保留独立加密备份。此前临时签名版本不能保证直接覆盖安装；请勿在未备份素材及配置时卸载旧版。固定签名首版安装完成后，后续同包名、同签名及递增构建号的版本可覆盖升级。

## 客户验证文案

Android 与 Windows 共用 `shared/config/challenge_prompt.txt`。测试版内容为“请选择所有包含雪饼的图片”。制作不同客户的安装包时，只需在构建前将其中的目标名称改为对应客户的名称；无需修改两端界面源码。文案随安装包内置，不向用户提供修改入口。验证答案仍由素材分类决定，不依赖文案或图像识别。
