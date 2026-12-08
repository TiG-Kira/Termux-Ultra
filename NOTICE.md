# 📢 公告 - 261209 更新

> 这里是 Termux Ultra 公告栏～ 随时过来查看重大问题修复、新功能速览、偶尔的八卦以及....
> 广告位(ﾉ´ヮ`)ﾉ*: ・゚✧ 当然不是收钱的～ 有什么想分享的可以过来分享，咱收集一下会贴上去～
> 如有问题或建议，欢迎到 [Issues](https://github.com/TiG-Kira/Termux-Ultra/issues) 反馈。感谢每一位用户的支持！

## 版本速递

### 船新UI！（好像也不那么新）（5.0.0）
最近修隔壁项目修的头秃了，求生发水推荐（不是）
5.0.0.R15 更新了一些有意思的东西，例如总览页现在最上方显示了一条梗概，包括了会话、CPU、内存以及设备温度的提示。
以及柔光玻璃+正式作为Termux Ultra的新默认UI。当然了老伙计，原先的默认还在——被改成了“经典”选项，ta一直都在~
终端页在结束会话的控制台提示大幅度空白区域的问题也进行了修复。以及——这次我对某些页面做了DPI适配。
（终于————小米15/17/一加15可以看到文件页面的文件两个字了吗？）
当然老伙计————要是有什么其他意见，快去提issue。

### 新柔光玻璃+ (4.6.0)
这次正式用了miuix 0.9.5-rc01的相关blur代码，模糊更稳定，彻底解决了慢速移动模糊抖动的问题。

### MS-DOS! (4.5.0)
哎呀~ 双十一来了你们剁手了吗？我....不买立省百分百（确信）。
新版本给大伙带来了MS-DOS模拟器的新功能，当前模拟的是 @microsoft 的 microsoft/ms-dos，开源的MS-DOS 4.0版本（不是大家熟悉的5.0~）并为Termux做了一定的精简。
支持在控制台操作或者在VNC上操作。

哦，当然亲爱的，QEMU with VNC 是可以跑 MS-DOS 5.0 的~或者自己在配置完换个镜像就可以了。

### Rustdesk 支持（4.3.0）
本版本支持Rustdesk!远程页可以接入Rustdesk链接了（仅限v8a架构）～
另外带来了全新液态玻璃底栏和液态玻璃UI层。


## 🗞️ 圈里随便唠唠（不定期更新）
### 一、安全对齐、风险治理是主线

1. **头部巨头集体讨论 “踩刹车”**：Anthropic CEO 公开主张给前沿 AI 留 1–2 年缓冲期，已经推迟下一代模型预训练；OpenAI 奥特曼等人同步发文，呼吁为超级智能设立安全边界、管控递归自我改进风险[智源社区](https://hub.baai.ac.cn/?f_link_type=f_linkinlinenote&flow_extra=eyJpbmxpbmVfZGlzcGxheV9wb3NpdGlvbiI6MCwiZG9jX3Bvc2l0aW9uIjowLCJkb2NfaWQiOiJhYWRmNzI4MmRjOTJhOWRjLTg1YTY2M2RhZDA0Y2JiMzUifQ%3D%3D&tag_id=1004)。
2. **Claude 新政策限制密码破解**：Anthropic 刚更新条款，禁止利用 Claude 开发、改进密码破解以及攻击标准 / 后量子密码的数学求解，防范 AI 加速攻破加密体系，同时说明正常漏洞修复、加密研究不会一刀切封禁[财联社](https://www.cls.cn/detail/2556739?f_link_type=f_linkinlinenote&flow_extra=eyJpbmxpbmVfZGlzcGxheV9wb3NpdGlvbiI6MCwiZG9jX3Bvc2l0aW9uIjowLCJkb2NfaWQiOiJmOTZjZTZjMTAxZDMwN2ZjLTc3MTNhNGJjODM5ODQ0N2YifQ%3D%3D)。
3. **美国立法呼声走高**：微软总裁呼吁美国国会在 2027 上半年出台全面 AI 安全法案，包含前沿模型评估、云服务商身份核验、危险能力限制、国际协同等方向。
4. **国内落地治理：城市智能体**：9 部门发文推进 “人工智能 + 城市治理”，目标到 2030 年建成一批自主可控的城市治理智能体，把 Agent 推向市政、房屋、工程监管等公共场景[人民网](http://finance-app.people.cn/n1/2026/1202/c1004-40844602.html?f_link_type=f_linkinlinenote&flow_extra=eyJpbmxpbmVfZGlzcGxheV9wb3NpdGlvbiI6MCwiZG9jX3Bvc2l0aW9uIjowLCJkb2NfaWQiOiJhMjEyNmZiM2NjMGU5ZmQzLWUwMjc0NWQwNDlkNTkxMzcifQ%3D%3D)。

### 二、Agent（智能体）生态竞争

行业共识已经从 “比拼大模型跑分” 转向智能体落地：

- 英伟达、微软、OpenAI、Notion 推进跨平台智能体互操作标准，目标让 Agent 共享技能、插件互通，降低企业集成成本；
- 国内论坛和政策持续强调智能体是 “人工智能 +” 落地抓手，但也指出供需匹配、商业闭环、安全管控仍是短板；
- 多模态 Agent 同时在视频生成、3D、机械设计、科研自动证明等垂直方向持续迭代。

### 三、模型迭代方向变了：重效率、重垂直

不再单纯堆参数：

- 各家新版本主打降推理成本、减少 token 消耗、提升单位价格下的复杂任务能力；国内 Qwen、GLM，海外 GPT、Gemini 都在这条路线更新；
- 开源权重供给出现收缩趋势，开源与闭源前沿模型的能力差距有所拉大；
- 科研方向亮点：腾讯开放权重模型辅助解决一批未解数学问题，公开推理轨迹，带动自动定理证明方向讨论；谷歌上线新版图像生成编辑能力。

### 四、算力、芯片与资本

- OpenAI CFO 表态：GPU 已经被华尔街认可为一类资产，旧卡持续复用，算力短缺继续重塑融资方式；同时披露 OpenAI 现金储备、广告业务收入快速增长，暂无明确 IPO 时间表[华尔街见闻](http://m.toutiao.com/group/7717009840182182463/?f_link_type=f_linkinlinenote&flow_extra=eyJpbmxpbmVfZGlzcGxheV9wb3NpdGlvbiI6MCwiZG9jX3Bvc2l0aW9uIjowLCJkb2NfaWQiOiI3NTZlZjhiMzAxOTEwNTZlLTVkM2M5ODYyY2M5OWI5OGYifQ%3D%3D)；
- 后量子加密风险被重点预警：AI 数学能力提升带来对密码体系的潜在威胁，不少安全厂商提前加速迁移计划。

### 五、应用与争议

- 生成式视频、本地端侧模型、机器人（含嵌入式仿生机器人自主导航）持续有 Demo 和产品放出；
- 深度伪造、AI 辅助数据泄露、版权、内容溯源依旧是伴随应用爆发的长期争议话题。


## 📢 广告位招租啦

欢迎投稿 termux 的实用小工具～ 好用的工具会出现在广告位免费推广哦。

## 群聊

970728861
不要在意群Bot，那就是个欢迎姬。
