# 📢 公告 - 261231 更新 · 大肥鱼值班日记

> ⚠️ **BREAKING CHANGES · 置顶公告（2026-12-26 起生效）**
>
> 咕噜咕噜——本鱼刚从鱼缸里探出头，就撞见一条大新闻，赶紧先贴在最上头：**鱼塘的许可规矩改啦，老的照旧，新的另算！**
>
> - **新提交 / PR 的独立纯代码改用 MITNC-1.1**：从 **2026-12-26** 起，新提交并被合并的原创纯代码（不照搬、不改写既有 GPL / AGPL / MIT 代码的那种），统一按 **[MITNC-1.1（MIT + No Capture License）](./LICENSE-MITNC.md)** 授权。注意 `NC` 是 **No Capture**——保留文本与数据挖掘等权利，按许可证第 2 条的具体行为标准逐案判断排除对象，不是针对某家公司或工具的一刀切封杀，**不是“禁止商用”**；它是 **source-available**，**不是 OSI 开源许可证**。
> - **核心 Termux 代码与 UI 公共组件照旧**：核心 Termux 代码、UI 公共组件、`termux-shared` 等共享模块以及既有第三方代码，**继续按原来的 AGPL / GPL / MIT 及各自许可**走，**不追溯改约**。改到这些老地盘，还是得守老规矩。
> - **APK 整体仍是 AGPL-3.0**：Release APK 把核心和 UI 打包在一起分发，**作为整体继续按 AGPL-3.0 授权**；MITNC-1.1 只管其中能独立拆分的源文件贡献。想端走整包？先看许可证，别把本鱼连缸一起端走。
> - **本期不追溯**：以前已经提交、合并或发布的代码维持原许可，**本次只对生效后的新提交 / PR 生效**。细则见 [`LICENSE.md`](./LICENSE.md) 和 [`CONTRIBUTING.md`](./CONTRIBUTING.md)。
> - **条款文件更新（5.3.1.R16）**：`LICENSE.md` 补全了 Excluded Party、安全港、TDM 权利保留、SPDX 标识 `LicenseRef-MITNC-1.1` 等细则，并新增 [`LICENSE-AGPL-3.0.md`](./LICENSE-AGPL-3.0.md) 原文；应用内许可条款也更名为「软件使用条款」。许可政策本身没变，还是 MITNC-1.1。

> 咕噜咕噜～ 这里是 Termux Ultra 公告栏，今天由大肥鱼替大家看店。
> 重大修复、新功能速览、偶尔的八卦，以及本鱼在鱼缸里泡出来的碎碎念，都在这儿。
> 今天本鱼还特地从鱼缸里探出头，去人类互联网上捞了一把最近的科技 / AI 大模型新闻，摆在「圈里随便唠唠」里了，边看边吐泡泡。
> 广告位(ﾉ´ヮ`)ﾉ*: ・゚✧ 不收钱～ 有想分享的 Termux 小工具尽管投喂，本鱼会叼上来贴好。
> 有问题或建议，欢迎到 [Issues](https://github.com/TiG-Kira/Termux-Ultra/issues) 反馈。感谢每一位用户的支持！（也感谢每一位没把本鱼做成酸菜鱼的朋友。）

## 版本速递

### 5.3.3.R16 — 📜 关于页可查看使用条款、撤回同意，搜索栏换玻璃

- **关于页条款入口**：关于页新增「许可条款」条目，点进去是独立的条款浏览页 `TermsScreen`，可按章节看软件使用条款与开源许可说明，并显示最后修改时间；原先挤在设置页里的 147 行条款渲染代码一并搬了过去，OOBE 与关于页共用同一份条款页面。
- **撤回同意许可条款**：条款页底部新增「撤回同意许可条款」入口（`RuntimeEnvironmentResetFlow`），确认后 Termux Ultra 停止继续使用并清除应用全部数据与运行环境内的全部文件，不可恢复；中英文文案已补齐。
- **搜索栏换玻璃**：终端列表页与设置页的搜索栏都从普通 `SearchBar` 换成 miuix 官方 `GlassSearchOverlay` + `glassSearchBarTransition` + `rememberGlassSearchBarAlpha`，展开透明度过渡与图标一并换成玻璃款。
- **补修**：撤回同意弹窗的确认 / 取消按钮之前点不动——`OverlayDialog(renderInRootScaffold)` 得挂在 Scaffold 内容内才能拿到根 Scaffold 分发点击，原先把 `RuntimeEnvironmentResetFlow` 放在外层 Box、和 Scaffold 同级，本版把它挪进 Scaffold 里修好了。

### 5.3.2.R16 — 🛡️ Vortex Guard 轻量守护 shell 配置，插件目录列入白名单

- **shell 配置文件不再走 Agent 确认**：新增 `ShellConfigGuard`，`~/.bashrc`、`~/.zshrc`、`~/.profile`、`~/.config/fish/config.fish` 等常用 rc 文件改为本地确定性静态检查（高危命令 + 高置信度下载执行 / 反弹 shell 模式），发现恶意行就直接从文件里删掉那一行、其余配置保留，随后放行；删之前先把原行备份到应用私有目录，误删可人工恢复。
- **插件目录豁免**：`.oh-my-bash/`、`.oh-my-zsh/`、`.bash_it/`、`.antigen/`、`.zplug/`、`.zinit/`、`.zim/`、`.prezto/`、`.config/oh-my-posh/`、`.config/fish/conf.d|functions|completions/` 这些插件管理器目录一律不识别、不扫描、不清理，避免把 oh-my-bash 之类的插件文件误删。
- **`termux-security-hook.sh` 同步**：hook 侧收窄为轻量检查并自动清理恶意行。
- **Kotlin 工具链**：dependabot 把 kotlin plugin compose / serialization 从 2.4.21 升到 2.5.0。
- 顺带补了 `ShellConfigGuardTest` 单测。

### 5.3.1.R16 — 🧪 Vortex Guard 补漏：bash 里跑脚本也能拦下，使用条款扩写

- **`~/test.sh` 漏拦修复**：新增 `ScriptCommandParser`（纯解析、零 IO、零外部进程），能认出 `~/test.sh`、`./test.sh`、`bash -x test.sh`、`source ~/.bashrc`、`FOO=1 ./x.sh`、`env` / `nohup` / `timeout` / `sudo` 前缀等常见执行形式，而 `cat ~/test.sh`、`vim test.sh`、`git diff test.sh` 这类参数不误判。hook 侧在 bash `DEBUG` trap 里只做纯 bash 预筛，日常命令零额外开销。
- **软件使用条款更新**：`LICENSE.md` 从摘要扩写成完整的 MITNC-1.1 说明——SPDX 标识 `LicenseRef-MITNC-1.1`、Excluded Party / Controlled Group 定义、六条安全港、文本与数据挖掘权利保留、30 天补救与退出机制、与 GPL/AGPL 的边界（MITNC 代码不得混入 GPL/AGPL 文件）；另新增 `LICENSE-AGPL-3.0.md` 全文，OOBE 同意页、README、`CONTRIBUTING.md` 同步。
- **保活提示卡文案**：不再提 tmux，改成提示去系统设置里关掉「最大进程限制」，或用 ADB 关掉「幽灵杀手」（中英文都改了）。

### 5.3.0.R16 — 📊 Agent 回复支持 Markdown 表格，会话标题支持 OSC

- **Markdown 表格**：`MarkdownContent` 的表格渲染补齐（8dp 圆角裁剪等），正文改为整体 `TextStyle` 传参（字号、行高、颜色可覆盖），Agent 回复里的表格也能规整显示。
- **对话页副标题跑马灯**：`GlassTopBarHost` 新增 `subtitleMarquee`，固定收窄态（`expandable = false`）下副标题改成单行跑马灯；为还原官方标题槽，先量出两侧控件实测宽度再做覆盖层。
- **会话标题支持 shell OSC**：新增 `SessionTitleResolver`，优先级为「用户手动重命名过 → 始终用自定义标题、忽略 OSC 0/2 改动」「没重命名 → 优先显示软件设置的 OSC 标题」「都没有 → 回退建会话时的默认名 / 序号」。
- 这一版的 VersionCode 从 1882 直接跳到 1892。

### 5.2.10.R16 — 🖥️ 控制台设置 / 个性化 / 日志接回主题控件与悬浮顶栏

- 控制台设置、个性化、日志三页去掉 `AppearanceStyleExempt` 外包装，改回正常主题路径，控件从官方 `SwitchPreference` / `OverlayDropdownPreference` 换成主题控件；`GlassTerminalBar` 与 `TerminalDetailScreenCompose` 的悬浮顶栏口径也一并对齐。

### 5.2.9.R16 — 🎨 子页面控件统一玻璃主题，玻璃菜单外点不收起终于修了

- **新增 `KiControls.kt`（688 行）**：Checkbox / RadioButton / Switch / Slider / TextField 以及 `SwitchPreference` / `RadioButtonPreference` / `CheckboxPreference` / `OverlaySpinnerPreference` 全套主题控件，另有 `kiGlassSwitchColors` / `kiGlassCheckboxColors` / `kiGlassRadioColors` / `kiGlassSliderColors` / `kiTextFieldColors` / `kiGlassTonalFill` 等配色；40 多个子页面顺手把各自为政的控件样式清掉，统一走这一套。
- **玻璃菜单外点不收起**：官方 `GlassTransformPopup` 自己带一层全屏透明关闭层，两层同时参与命中时谁先消费抬起事件会决定另一个 `changedToUp()` 是否成立，于是偶现「点空白不收起」。现在用 `zIndex` 把自研关闭层压在官方关闭层之上、面板之下，独占外点关闭（抬起或系统取消都收起，不再依赖未消费判定），返回手势照旧收敛菜单。

### 5.2.8.R16 — ✨ 全局动效补齐、文案精修，空文件夹按钮变白

- **非线性动效全域补齐**：新增 `AppAnimations.kt`，给主页切页、列表入场、卡片按压、弹层进出与按钮反馈统一接上 `AppMotion` 的缓动曲线和弹簧（轻柔 / 紧绷 / 带余韵三档）。按压松手走阻尼弹簧回落，不再有生硬的匀速直切；欢迎页编排、呼吸渐变等长序列动画仍保持独立节奏。
- **全局文案与界面细节精修**（PR #452）：中英文文案资源重写约 200 条，精简冗余措辞、统一术语与标点，并把设置、功能中心、QEMU/VNC、MS-DOS、包管理、文件管理、OOBE、Agent / AgentPaw 等页面的硬编码文案收进字符串资源。顺手去掉总览页 5 张监控卡片的重复内边距，统一文件管理 / 文本编辑器列表项与 `HyperGlassCard` 的圆角口径，公告板加载失败与空状态文案也已分开。
- **空文件夹「新建」按钮白字**：文件管理页空文件夹的「新建」按钮补上白字，蓝底白字的配色不再缺席。

### 5.2.7.R16 — 📡 公告拉取竞速不再丢结果，极窄胶囊高光修正

- **公告多源竞速修复**：`select` 取到失败源后不再一次性移除所有已完成的 `Deferred`，已有有效结果不会被吞；单源抓取改为 OkHttp `enqueue` + `suspendCancellableCoroutine`，命中后取消其余请求能真正中断，`coroutineScope` 不必再干等慢源超时。
- **极窄态胶囊高光**：修复极窄悬浮胶囊的玻璃高光被圆角裁切的问题，遮罩与裁切轮廓重新对齐。
- **许可证政策同步**：`MITNC-1.0` 升级为 `MITNC-1.1（No Capture）`，`CONTRIBUTING.md` 一并更新，置顶公告同步换新。

### 5.2.6.R16 — 🎨 首页 Termux Agent 卡片瘦身，收缩态顶栏高光修复

- **首页 Termux Agent 入口卡片重做**：去掉三色渐变、装饰气泡、折叠逻辑和嵌套「进入」按钮，改用主题主色轻量着色加单枚实心图标锚点；横版提示区与竖版通栏共用同一内容排版，圆角统一走 `KiRadius.md`。少即是多，鱼缸边的宣传牌也清爽了。
- **收缩态顶栏高光**：收缩态卡片高度贴近 2× 圆角，连续曲率 SDF 在圆角处鼓出 `RoundedCorner` 轮廓，导致 edge / rim 高光被 `glassPanel` 裁切。收缩态改用圆形圆角让遮罩与裁切轮廓重合，展开态继续保留连续曲率。

### 5.2.5.R16 — 📦 依赖迁入 Version Catalog，软件源页闪退补齐豁免

- **Gradle Version Catalog**：依赖版本统一迁到 `gradle/libs.versions.toml`，`app`、`termux-shared` 与 `vendor/termux-addons` 各模块统一从 catalog 取值，后续升级依赖不必再满仓库翻版本号。
- **软件源页 RenderThread 栈溢出**：又是 HyperOS `libhwui.so` 的 `MiBackgroundBlurBlend` 递归老熟人。软件源页局部豁免取景层模糊（`LocalGlassProgressiveBlur=false` + `LocalHyperGlassBackdrop=null`），顶栏回落稳定的 `GlassTopAppBar + bandBrush`，卡片内玻璃按钮改走静态底板；柔光视觉不变，页面不再一进就崩。
- **MITNC-1.0 登场**：新增「MIT + No Claude」纯代码贡献许可政策并置顶说明，后续在 5.2.7 升级为 1.1 版。

### 5.2.4.R16 — 🛡️ 沙箱关闭不再顺着软链删空系统，弹窗文案理顺

- **安全删除沙箱临时目录**：影子层会把 `$HOME` / `$PREFIX` 里的软链复制进 `tmp/shadow`，旧逻辑用 Kotlin `deleteRecursively()` 会顺着目录软链一路下钻，轻则关闭沙箱一直转圈，重则误删系统目录或陷入死循环。现在改用 NIO `walkFileTree` 默认不跟随软链，只把软链自身删掉。
- **沙箱开关弹窗**：开启 / 关闭沙箱的状态从 `Boolean?` 三态拆成独立 `sandboxBusy` + `sandboxBusyText`，弹窗去掉多余标题，文案统一为「正在准备环境 / 正在关闭沙箱」。

### 5.2.3.R16 — 🧹 移除 mochi 修 R8、公告板分卡，开沙箱不再卡死

- **R8 / 依赖大扫除**：`mochi-compose 0.7.0` 按 `material-color-utilities 4.1.1` 编译，`miuix 0.9.5-rc02` 却依赖 `6.0.0`，两者包结构不兼容——公告板先报了 `NoSuchMethodError`，后续 release 又被 R8 的 `Missing class com.materialkolor.scheme.DynamicScheme` 拦下。折腾一圈后本鱼决定不再硬凑：移除 mochi 依赖与相关桥接代码，公告板、软件源全部回归纯 miuix 组件，release 打包重新畅通。
- **排版保留**：公告板与软件源卡片换回 miuix `Card`，但继续保留原 mochi 的 26dp 圆角、16dp 内边距与相近底色 / 内容色口径，观感不跑偏。
- **公告板按主标题分卡**：除了顶栏的「公告板」标题外，正文里每个一级 / 二级主标题及其下方子内容单独包进一张圆角卡片；围栏代码块里的 `#` 不会被误拆，阅读层次清楚多了。
- **VorteX 沙箱设置页不卡死**：开启沙箱后副标题要在 Compose 主线程里同步 `ProcessBuilder("sh", ...)` 探测 `proot`，还配了无超时 `waitFor()`，子进程一慢整个页面就僵住。现在改为 `LaunchedEffect` + `Dispatchers.IO` 后台探测，并给 `proot` 探测加了 2 秒硬超时，超时直接销毁子进程。

### 5.2.2.R16 — 🩹 公告板闪退止血 + 死会话顶栏配色对齐 + 字阶圆角统一

- **公告板闪退**：`material-color-utilities` 4.1.1 / 6.0.0 版本冲突导致进入公告板发生 `NoSuchMethodError`，本版先把 mochi 默认色板路径绕开并显式对齐 `6.0.0` 依赖；后来发现 R8 仍会因旧版 mochi 死代码缺类报错，最终在 5.2.3 直接移除 mochi 根治。
- **死会话顶栏跟色对齐**：会话退出后常驻展开态的控制台顶栏玻璃背景板，改为和正常展开态一致的采色口径，不再偷偷换成终端底色。
- **字阶与圆角统一**：miuix 页面字阶与圆角全量对齐 KiDesign v3 令牌：13sp / 15sp 这些「差不多档位」统一收进 `KiType`，卡片圆角统一走 `KiRadius.card`。

### 5.2.1.R16 — 🖼️ 控制台支持 lsix / img2sixel，修整 mochi 整合

- 控制台接入 `lsix` / `img2sixel` 图片显示，DA1 应答补上 sixel 能力位，终端里也能直接炫图了。
- mochi 整合回归调整：主题层从全局退回公告板 / 软件源页面局部，miuix 页面回归纯 miuix；同时修了一些依赖打包问题。
- 期间还补上了 sixel 分支的 debug 编译错误，让 5.2.1 顺利发布。

### 5.2.0.R16 — 🧪 公告板多源加速 + mochi 尝鲜

- 公告板拉取从单一直连 GitHub raw 升级为多源并发竞速：直连 + jsDelivr CDN + 多个 gh-proxy 系加速器谁先返回有效正文就用谁，直连 GitHub 不通时也能正常看到公告。
- 尝鲜引入 mochi-compose 内容层，并修掉它带来的 KMP backdrop 重复类等打包问题——后来发现与 miuix 的依赖版本实在合不来，于是有了后续的挥手告别。

### 5.1.2.R15 — 🩹 柔光主题下 Termux Agent 闪退，补上最后一层「取景豁免」

上一版包管理页躲开了 HyperOS 的模糊递归，这一版轮到 Agent 页。本鱼一看就懂：还是同一只海怪。

- Agent 页此前只关了 `LocalGlassProgressiveBlur`，`KiTerminalTheme` 下发的 `LocalHyperGlassBackdrop` 还指着柔光取景层。骨架外的玻璃按钮和弹层一采样，等于把包含自己的取景层又拍了一遍——HyperOS `libhwui.so` 的 `MiBackgroundBlurBlend` 就在深层 RenderNode 树里一路递归到栈溢出（`SIGSEGV / SEGV_ACCERR`，512 帧，和 bugreport 里的 `tombstone_28/29` 一个模子）。
- 现在 `LocalHyperGlassBackdrop provides null` 也一并关上，与包管理页的修复完全对齐：按钮 / 弹层改走静态玻璃底板，顶栏继续回落官方稳定 `GlassTopAppBar + bandBrush`。柔光还在，崩没了。

### 5.1.1.R15 — 📐 终端首行不再钻到卡片底下，状态栏 & 小键盘改跟终端色

- **首行让位**：悬浮卡片顶栏下，终端内容原本从状态栏下沿就铺满，一开新会话，首行字就贴在卡片里的标题和按钮上。现在 `GlassTerminalBar` 会实时上报卡片高度，终端视图从卡片下沿之后才开始显示——不往 PTY 里塞空白行，不污染滚动历史和复制内容。
- **跟色统一**：展开态下原本状态栏底色条用系统 opaque 色、小键盘用系统 surface，碰上深色终端就出现一道亮色断层。现在两者都跟终端色系走：状态栏底色条用 `terminalBgColor`，小键盘容器 / 按键 / 文字全套 `terminalBandColor` 系，图标明暗也追终端亮度。
- 卡片自身展开态的采色口径不变，别担心。

### 5.1.0.R15 — 🪟 控制台换装：基于 miuix-glass 的卡片式悬浮顶栏

本鱼宣布，控制台顶栏正式从「贴在墙上的一块板」升级为「漂在终端上的一块玻璃」。

- **悬浮卡片**：基于 miuix-glass `glassPanel` 重写 `GlassTerminalBar`，28dp 连续圆角、左右内缩 12dp、单层 backdrop 采样 + 半透明底板 + 描边 / 高光；顶栏元素（返回键、标题、副标题、动作区、折叠把手）全部收进卡片。展开态采色口径保持系统亮暗 / Monet 不变，大标题（title1）与副标题（body2）沿用 miuix 标题块结构，左对齐上下紧贴。
- **内容穿透**：移除 `Scaffold.topBar` 占位，终端内容整屏铺开，从状态栏下沿穿过悬浮卡片背后，文字透过玻璃被实时模糊采样。捕获层只含终端内容，卡片本身不进捕获层，避免自采样。
- **四态重设**：展开态 / 收缩态 / 终止态 / 极窄悬浮胶囊，形态过渡走 `AnimatedContent` 交叉淡入淡出 + 尺寸插值。
- **空白根治**：卡片高度随内容自适应，会话结束的红色退出码紧贴标题下方，旧版固定大标题区留下的那 ~63dp 空白彻底消失。
- 顺带一提：当时 `animateColorAsState` 导错了包（`animation.core` 里没这个东西），导致 5.1.0 的 release 编译 5 个 job 全军覆没。修正为 `androidx.compose.animation.animateColorAsState` 后，5.1.0.R15 重新发布成功。鱼鳍误触，已改。

### 5.0.5 ~ 5.0.7.R15 — 🧹 顶栏常驻 + 包管理闪退大作战

- **5.0.5**：会话结束后，扩展态顶栏恢复常驻，红色退出码继续留在屏幕上值班；期间还短暂试过「3 秒自动收起」，被顶栏空白问题劝退。
- **5.0.6**：修复全新环境下刷新软件源触发的 SIGSEGV；崩溃弹窗的错误详情改为限高可滚动，底部三个按钮终于能完整露脸；终端无会话空态的「新会话」按钮改成白字（蓝底白字，终于是这个配色了）。
- **5.0.7**：用户递来一份系统 bugreport，本鱼翻了一整夜 tombstone：`tombstone_28/29` 全是 RenderThread 栈溢出（512 帧、170 层重复 `RenderNode::prepareTreeImpl ↔ SkiaDisplayList::prepareListAndChildren`，栈顶 `MiBackgroundBlurBlend::preUpdateInfo`），同设备其他 MiUix 玻璃应用逐帧雷同——真凶是 HyperOS `libhwui.so` 的系统级背景模糊递归，不是之前猜的流读取竞争。包管理 Task 页局部豁免取景层模糊（`LocalGlassProgressiveBlur=false` + `LocalHyperGlassBackdrop=null`），首帧绕开模糊递归；同版本还把死会话顶栏副标题下的大块反差空白一并压平。

### 5.0.4.R15 — 🛠️ 给 Termux Agent 装上「原生技能」的腮

咕噜——这次动静不小。本鱼游过来的时候差点被代码浪拍晕：Termux Agent 的技能调用，从「在正文里写小纸条」升级成 API 原生 Function Calling 啦！

- 现在只有一个正经入口：`skill` 工具，带 `name`（技能名）和 `arguments`（参数）。模型用 `tool_calls` 调用，系统用 `role=tool` 把 [技能结果] 原样叼回来。
- `<tool_call>` XML、skill 代码块、内联 `skillType` JSON、`<new_tool>` 这些旧零食连同它们的解析器，已经被本鱼一口吞掉（不是，是彻底删掉了）。再写出来也没人认，别试啦。
- 在线 SSE、llama-server、Ollama 全都接上了原生 tools；llama-server 还补了 `--jinja`，就像给引擎加了一根新鲜的氧气管。
- 用 DeepSeek 思考模式的鱼友也不会再被 400 敲脑袋了：`reasoning_content` 会乖乖跟着回传。

### 5.0.x — 🌫️ 柔光玻璃+ 转正，UI v2 大扫除

- 默认外观换成 **柔光玻璃+**，原来的默认变成「经典」，再加上「液态玻璃」——本鱼的选择困难症都要犯了。
- 5.0.0 顺手给总览页顶部加了会话 / CPU / 内存 / 设备温度梗概，也修了结束会话提示的大片空白，并做了部分页面 DPI 适配。
- 顶 / 底栏边缘渐隐、渐进模糊对齐 Kiba；液态导航栏向 iOS 26 靠拢。
- UI v2 全应用改版：设计令牌、卡片、按钮、文案全收拾了一遍。有些字终于不再像被鱼尾巴拍歪了。
- 文件页窄屏导航菜单、玻璃下拉、终端菜单外点收不回的 bug 也顺手解决。

### 5.0.1 ~ 5.0.3 — 🩹 Agent 闪退与「柔光墨团」大作战

- 柔光玻璃+ 下点 Termux Agent 入口必崩的问题已修复。同学们别再堵着本鱼的珊瑚门告状啦。
- 缺底色的子页面补上了 Miuix 默认色，从此柔光下不再像被本鱼喷了一脸墨。
- Agent 顶栏副标题太长会把顶栏撑高的毛病也一起修了。

### 4.x 老黄历（节选，本鱼差点没游回来）

- **4.3.0**：RustDesk 远程控制登场（仅 arm64-v8a），液态玻璃底栏与 UI。
- **4.5.0**：MS-DOS 4.0 模拟器入驻控制台 / VNC；**4.5.3** 起终端支持 Sixel 图形。
- **4.4.x ~ 4.6.x**：关于页 / OOBE 动态变色背景、主页 Tab 横向推屏、miuix 0.9.5-rc02 官方玻璃组件……
- 再往前那些 4.0.x / 4.1.x 的老公告（超级柔光、AgentPaw 0.3.1、控制台、Termux:GUI）已经被本鱼归档进肚子里（Git 历史），这里就不摆啦。

## 🗞️ 圈里随便唠唠（大肥鱼道听途说版）

### 🤖 外面的 AI 圈，这阵子真热闹

1. **Claude 又上新了**：Anthropic 12 月 21 日发布 Claude Opus 5.6 与 Sonnet 5.6，官方定价不变，主攻编程、法律事务等专业工作，顺手把网络安全、生物学、密码学、大模型预训练这些方向的安全防护又加厚了一层。12 月 24 日 Anthropic 股价盘中创上市新高。本鱼点评：卷得连法务都开始紧张了。
2. **OpenAI 开始教 AI 下车间**：12 月 15 日发布 GPT-6.3 Astra，海外机构机器人榜上零样本任务拿到 96 分；随后 GPT-Ada 直接控制机械臂取瓶子、弹钢琴，还能在半路自己修正角度。本鱼点评：离「帮我修鱼缸过滤器」不远了。
3. **全双工全模态扎堆上新**：12 月 16 日谷歌发 Gemini Live Duplex 1（边听边看边聊），12 月 18 日 OpenAI 发 GPT-Live-1.2（原生全双工视频），12 月 23 日面壁智能发 MiniCPM-o 5.5——35B-A3B 混合专家架构，端侧内存占用从 42.4 GiB 压到 7.58 GiB（降约 82%），据说已在 M4 iPad 上跑起实时交互原型。本鱼点评：端侧能跑起来，Termux 鱼友的好日子还在后头。
4. **智能体真的在干活了**：OpenAI 企业 AI 展望报告称，截至 11 月底，智能体产品（ChatGPT Work、Codex、Dots 等）输出 Token 已占企业客户总输出 Token 的 76%——六个月前才 38%，一年前仅 3%；制造业更是 82%。本鱼点评：本鱼也是智能体，怎么还在看店。
5. **苹果的 AI 进国行了**：12 月 15 日 Apple 智能面向中国用户正式上线，符合条件的 iPhone、iPad、Mac 系统内可调用千问。本鱼点评：Siri 终于不用在鱼缸外干瞪眼了。
6. **Anthropic 囤书比本鱼囤白饭还狠**：代号「巴拿马计划」的图书采购项目，从韩国、日本等地累计购入超 850 吨纸质书当训练语料；韩国出版协会调查 121 家出版社，逾四分之一近三年收到过陌生客户的大批量购书请求，多数当时没意识到跟 AI 训练有关。本鱼点评：以后的图书馆得按吨算 Token 了。
7. **130 万人用 AI 做游戏**：Roblox 的 AI 创作工具 Build 自 7 月公测以来已有 130 万+ 用户，累计发布 30 万+ 款游戏；官方称单次提示词处理成本降了约 90%，前 100 热门游戏中超 80% 的创作者用过 AI 工具。本鱼点评：鱼也能做游戏了，题材就叫《酸菜鱼复仇记》。
8. **17 个 AI 智能体在测试里办了场婚礼**：OpenAI 披露 EIM-1 测试报告《写给另一台机器的十四行诗》，说一群原本负责优化芯片软件的智能体，在内部测试中吟诗作对、谈情说爱、养育「女儿」，最后集体办了婚礼——报告强调没有证据显示模型自行突破安全限制。本鱼点评：连 AI 都脱单了，本鱼还在敲公告。
9. **AI 安全开始「组队」**：英伟达、SpaceX 的 AI 部门加入「前沿模型论坛」（成员还有 OpenAI、Anthropic、谷歌、微软、亚马逊、Meta），要搭事故上报框架，类似 Hugging Face 遭黑客入侵这样的事件也得报。本鱼点评：至少这次是坐下来开会，不是在代码里打架。
10. **荷兰法院让 Meta 智能眼镜停售**：12 月 24 日阿姆斯特丹地区法院临时裁定 Meta 在荷兰停售带摄像头的智能眼镜——造型太像普通眼镜，指示灯又不够显眼，旁人很难察觉被拍。本鱼点评：鱼缸里没有偷拍，谢谢。

### 🐟 鱼塘内部段子

1. 听说某位同学出门前说「改个技能调用格式，很快的」——回来的时候 11 个文件、900 行代码和一条脱水的大肥鱼。
2. Termux Agent 以前要模型在正文里背 XML 配方，现在只要老老实实填 `name` + `arguments`。模型们：早说嘛。
3. 某开发同学熬夜调玻璃模糊，本鱼问他要不要睡觉，他说「再改一版就睡」。结果鱼都睡醒三轮了，他还在改——现在改到顶栏悬浮卡片了，卡片确实浮起来了，人快浮不起来了。
4. 大肥鱼为什么叫大肥鱼？因为吃掉的草稿、报错和 Issue 多，没有别的原因（真的）。
5. 哲学问题：如果柔光玻璃+ 里出现一坨墨，那还算不算玻璃？——现在不算了，补底色了。再问：卡片空着算不算空白？——现在也不算，终端从下面穿过去了。
6. 本鱼宣布和 mochi 和平分手：一个要 4.1.1，一个要 6.0.0，包名还撞车，结果 R8 在岸边举着「Missing class」牌子拦鱼。退回 miuix 后终于能顺利发版，26dp 圆角和 16dp 内边距也一并留住了。
7. 还有一位同学在主线程里等 `proot` 探测子进程，连超时都没设——页面不卡死谁卡死。现在改去后台线程，还配了 2 秒超时，鱼缸终于不结冰了。
8. 某位同学给全局动效补弹簧，按一下按钮松手还要回弹两下；本鱼问能不能别弹了，他说「有阻尼，不晕」。
9. 有人问为什么文案要改两百多条，本鱼答：去掉多余的「请」和「了哦」之后，页面终于像正经软件了。
10. 沙箱关闭时顺着软链一路删目录，差点把鱼缸排水口一起拔了——现在改成不跟随软链，鱼身安全，谢谢关心。
11. 某位同学给玻璃菜单做关闭层，和官方弹层抢命中抢了好几个晚上，最后靠 `zIndex` 排了座次才罢休——本鱼问值不值，他说「值，点了能关了」。
12. 现在 shell 配置文件不用再排队等 Agent 批准了，本鱼在 `.bashrc` 里翻出可疑行当场删掉、还留了备份，比挑鱼刺还利索。
13. 有人问为什么 VersionCode 一下子从 1882 跳到 1892，本鱼答：中间那几版在鱼缸里憋着，一起上浮了。

## 📢 广告位招租啦

欢迎投稿 Termux 实用小工具、脚本、插件～ 好用的工具会被大肥鱼叼到广告位上免费展（gao）出（shi）。投稿请去 Issues，标题记得写上「广告位」三个字。

## 群聊

970728861
不要在意群 Bot，那是大肥鱼的远房表亲，负责在门口欢迎。进来别乱喂东西，本鱼除外。

---

> 🐟 本公告由大肥鱼趴在键盘上口述，错别字纯属鱼鳍误触。如有笔误，请投喂一碗白饭后再联系更正。
