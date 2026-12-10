# PuzzleAppLock

面向 Windows 的轻量级本地图片验证应用锁。仓库保持私有；最终商品名称待定。

## 已确认的产品规则

素材分三类，不设额外的正确答案标记：

| 分类 | 导入 | 使用 | 答案 |
| --- | --- | --- | --- |
| 人像 | 整图 | 自动均分为 3×3 的九个独立图块 | 正确 |
| 小物 | 整图 | 每张占一格，不切割 | 正确 |
| 固定素材 | 整图 | 每张占一格，不切割 | 干扰 |

将所有图块纳入同一素材池。每次随机抽取九个图块并随机排列；不要求每张人像出现，不固定各类别的数量，不要求恢复完整拼图。选中所有出现的人像碎片和小物，且不选固定素材，提交后通过。失败重新出题。素材数量不写死。全对或全错题的允许规则尚未最终确定。

开发阶段支持整图导入和验证预览。商品版本可在构建时内置素材，并彻底移除素材导入入口；不同主题复用同一套代码。内置素材并不等于无法被提取或修改，不能承诺绝对防篡改。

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
| 开源参考 | [PowerToys Always On Top](https://github.com/microsoft/PowerToys/tree/main/src/modules/alwaysontop)、[WinEventHook](https://github.com/OpenByteDev/WinEventHook)（先检查源码、目标框架、许可证和依赖，再决定是否复用） |
| 图片切割 | [WPF CroppedBitmap](https://learn.microsoft.com/zh-cn/dotnet/desktop/wpf/graphics-multimedia/imaging-overview) |
| 九宫格布局 | [WPF UniformGrid](https://learn.microsoft.com/en-us/dotnet/api/system.windows.controls.primitives.uniformgrid?view=netframework-4.8) |
| 随机抽取与判定 | .NET 标准库，按素材类别和图块 ID 判定，不做图像识别 |
| 系统托盘 | Windows Forms NotifyIcon |
| 商品素材 | 构建时内置资源；开发工具与商品运行时尽量分离 |

当前仅记录技术候选，尚未引入任何第三方代码或依赖。

## 第一阶段验收

1. 验证普通权限下能识别指定应用进入前台，显示验证窗口，并在用户取消时允许返回其他应用；确认任务管理器及退出方式仍可用。
2. 验证九宫格整图切割、随机抽取、随机位置、严格判定（漏选和误选均失败）；用占位素材测试。
3. 明确通过后的授权有效期及再次锁定时机，测试多窗口、切换应用、最小化、全屏和多显示器场景。
4. 测量 Windows 实机运行占用及发布包大小；确认可接受后再进行界面设计和商品构建配置。

目前尚未实现或构建应用，尚无实机测试结果。
