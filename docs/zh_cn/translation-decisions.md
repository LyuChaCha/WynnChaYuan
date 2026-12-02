# 简中团队的翻译取舍与建议

本文件记录简中团队在处理上游（繁中维护者）清单时，**与上游建议不同、或上游未给建议而由简中团队自定**的译法，供总项目侧阅读参考。后续有新的取舍会追加在对应批次下。

## 一般原则

- **单数 they 不硬译「他们」**。原文用单数 they 指一个人（多半是玩家）时，按语境选用「他」「那家伙」「这个人」「人家」，或直接省略主语（中文允许）。译成「他们」会读成一群人。
- **未交代长幼的一律不假定**。sister、brother 等没有上下文交代长幼的，用「姐妹」「兄弟」，不写「妹妹」「哥哥」。
- **键号可能漂移**。上游清单里的条目键（如 Lost Soles#014、The Strong Survive#743）在语料更新后可能错位，处理时以英文原文为准重新定位。

## 2026-12-01 批次（known-issues 34 条、quest-review 一/二部分 36 条）

与上游建议不同的取舍：

| 条目 | 上游建议 | 简中定稿 | 理由 |
|---|---|---|---|
| known-issues #7 B04-0694（Trick or treat, bane or boon. Pick your candy, pick your poison. The choice is yours.） | 不给糖就捣蛋，是祸是福。…… | 糖衣毒饵，愿者上钩；福祸自取，好自为之。 | 按固定搭配译出「不给糖就捣蛋」会破坏原文的对仗感；原文重点在 bane or boon 的二选一 |
| known-issues #8 B04-0742（Trick or treat, bane or boon.） | 不给糖就捣蛋，是祸是福。 | 福祸自取，好自为之。 | 同上 |
| known-issues #13 B10-0005 | 随着 Marius Twain 的死去，这个家族分崩离析…… | Marius Twain 死后，整个家族分崩离析…… | 措辞更紧凑 |
| quest-review #4 A Journey Home#096（Why are they coming from the border??） | （上游未给建议） | 等等，那是谁？为什么从边境那边过来？？ | 省略主语比硬补代词更自然 |
| quest-review #6 Aldorei's Secret Part II#241（her lost sister） | （上游只指出问题） | 为了与她失散的姐妹重逢 | 长幼未交代，用「姐妹」 |
| quest-review #7 Beyond the Grave#024 | 要是我今天早上买了面粉（局部） | ……大家都说我做的巧克力饼干是最好吃的。 | 「I'm told」译「大家都说」；chocolate chip cookies 作「巧克力饼干」 |
| quest-review #10 Mixed Feelings#028 | 快叫当局来！就是这个人放火…… | 快来人呐！就是那家伙放火烧了我的房子。 | 「叫当局」过于正式，不符摊贩慌张的语气；两处人称统一为「那家伙」 |
| quest-review #11 Mixed Feelings#061 | （上游未给建议） | ……杀了他！ | 单数 they，指玩家 |
| quest-review #18 The Feathers Fly Part II#1114 | （上游未给建议） | 他昏过去了？ | 同上 |
| quest-review #19 The Mercenary#093（his brother） | （上游只指出问题） | 反正我一直比较喜欢他兄弟。 | 长幼未交代，用「兄弟」 |

连带修正（上游清单点名「同一句/同任务还有同样问题」的条目，已一并处理）：

- A Journey Beyond #000、#012（「他们」指玩家）
- A Journey Home #031（「跟他们谈谈」→「跟他谈谈」）
- The Feathers Fly Part II #532、#569、#606、#1400（「认识他们」→「认识这个人/他」）
- Overture to Despair #229（「赤狐」→「红狐」，与《一叶知秋》一致）
- The Thanos Depository #025、#031、#032、#039–#042（原文均为 depository，「仓库」统一为任务名「储藏库」）
- discovery.json 中「躲藏的人们很快就被发现了」一句有两个版本（Nemract 写死地名版与 {p} 占位版），两条都已修正

跨档撞译的定案：

- 「Here you go!」在 Burning Bonds（Ready? → 开始收集）与 Aldorei's Secret Part II（递酒）两个任务中是同一条原文、全表只生效一种译法。quest-review #5 上游建议 Aldorei 作「来，给你！」，但在 Burning Bonds 语境读不通；简中团队定案两处统一为「好了！」（2026-12-01），递酒与开场两个语境都成立。

## 2026-12-01 第二批次（machine-checks 第 3～8 类）

这批含较多简中团队自定的取舍，按组记录如下。

### 撞名改名（第 5 类，10 组）

原则：已被 GLOSSARY.zh-cn.md 定译或占用的一边不动，改另一边；新名要求全语料未被占用。

| 保留（不动） | 改名（旧 → 新） | 理由 |
|---|---|---|
| Aura＝光环（萨满基础技能，术语表定译） | **Halo → 光轮**（法师技能；连带 gui.json「解锁光环技能」→「解锁光轮技能」） | 光环是定译，Halo 取光环之外形「光轮」 |
| Reverberance＝回响（战士，战吼多次命中） | **Echo → 回声**（刺客，分身复制攻击；连带 misc.json 解锁行） | Echo 取「复制上一击」的回声意象 |
| Tempest＝风暴（战士） | **Windstorm → 烈风**（弓箭手，箭矢风暴空中反冲） | 「狂风」已被 discovery 散文占用，用「烈风」 |
| Repulse＝斥退（萨满） | **Repel → 驱退**（弓箭手，箭盾推开近身敌人） | 推开＝驱退 |
| Shining＝闪耀（法师给队友的状态名） | **Shine → 耀光**（战士技能；连带 gui.json 解锁行） | 状态名引用面更广，改技能名 |
| Noxious Haze＝毒雾（刺客技能名） | **Noxious → 毒瘴**（该技能给的状态；连带 ability-terms.json 与刺客技能描述里两处「毒雾 {#}」→「毒瘴 {#}」） | 技能名与状态名分开，与其他语言一致 |
| Pressure＝压制（战士技能） | **Overwhelm → 压顶**（Major ID） | 取「泰山压顶」 |
| Purification＝净化（法师技能） | **Lustrate → 涤净**（Major ID） | Lustrate 本义即涤净 |
| Displacement＝位移（法师技能） | **Displace → 挪移**（Major ID） | 区分两者 |
| Desperate Measures＝孤注一掷（Major ID） | **All In → 全押**（Lootrun 项目，含 `{#}All In`、`All In:` 两条变体） | Lootrun  gambit 取赌博义 |

### 一名两译的选定（第 4 类）

| 原文 | 定稿 | 说明 |
|---|---|---|
| Mainhand Scale | 主手词缀 | 与 Offhand「副手词缀」对齐（含 `{#}` 后有无空格两个键） |
| Thorns（增益卡） | 近战反伤 | 与 raid.json、词条列一致 |
| 鱼类右键行 | 右键取鱼肉 | 与其他七种鱼一致 |
| Rye Grains | 黑麦谷粒 | 多数用法 |
| Party Finder | 组队查找 | 与其他三块名牌、聊天讯息一致 |
| Collect White Lilies | 收集白百合 | 与 misc.json 三处一致（含任务开始提示） |
| Stackpeak Eggs | **Stackpeak 蛋** | 三派写法中「Stackpeak 蛋」占多数（4 处），且与「Stackpeak 鹰」「Stackpeak 派」一致；npc 卡片与任务台词的「叠峰鹰蛋」、mini-quest 的英文均已统一 |
| Get the Potion | 领取药水 | 两个版本统一 |

### 其余

- 占位符顺序：Hollow Serenity#052 改为「{~2} 分钟……{~1} 句话」。
- 任务名：Temple of the Legends 两条「传说神殿」→「传奇神殿」、discovery 两条留英文的已译；The Passage 奖励列「幽径」→「通道」两条；Lost Soles 的 Beneath the Depths 已随上一批处理。
- Cluckles' Favourite Feather →「Cluckles 最爱的羽毛」。
- 问号候选两条均采纳：The Canary Calls#041「你在搞什么？！」、Ensemble of Hope#719「你懂吧？」。
- 第 7 类附带观察（major-id.json 说明里属性名一律留英文）判断为刻意，不改动。

## 2026-12-01 第三批次（stale-sources 110 条：原文更新跟进）

批量把 109 条旧 src 换成游戏的新原文并按新原文改译，要点取舍如下。

### 新增技能名（游戏 2.x 技能树改版的全新节点，简中定译）

| 原文 | 简中 | 备注 |
|---|---|---|
| Garrote | 绞杀 | 弓箭手（繁中：絞殺索） |
| Encore | 安可 | 萨满（繁中同） |
| Rollback | 回卷 | 萨满，Nature's Jolt 折返（繁中：回滾） |
| Controlled Blast | 精准引爆 | 弓箭手（繁中：精準引爆） |
| Rusted Maw | 锈蚀巨颚 | 弓箭手（繁中：鏽蝕巨顎） |
| Minefield | 雷区 | 弓箭手（繁中：雷區） |
| Barbed Barrage | 倒刺齐射 | 弓箭手（繁中：倒刺齊射） |

### 其他取舍

- **Explosive Trap、Bear Trap** 等机制名在叙述中保留英文（它们不是技能树节点名，语料里没有名称条目，按「技能名留英文」惯例处理）。
- 弓箭手召唤物统称 **Beasts → 野兽**；**Pets → 宠物**（与 gui.json 既有译法一致）。
- The Feathers Fly Part I#021（Gah! You startled me!）经核对现有译文「哇！你吓到我了！」意思已正确，未改动。

## 2026-12-01 批次（stale-sources 111 条处理后的校验收尾）

validate.py 在第三轮写入后报出的问题及其处理：

- **Elemental Exercise #000/#010/#029/#030、Taking the Tower #004/#006**（6 条）：换新原文后译文缺 `{#}` 属性图标，已按繁中同款写法补上（`{#}气属性{/}` 等），用字从简中对照表（气，不作「風」）。
- **Mushroom Man #035/#036**（2 条）：与 misc.json 同句不同译，统一为 misc.json 的既有版本（该版本语气更贴原文的结巴口误）。
- **ability-warrior#0084**（1 条）：`(Max {~} activations within {~}s)` 的数值顺序接反，改为 `{~3} 秒内最多触发 {~2} 次`（激活次数是原文第 2 个数值，秒数是第 3 个）。

## 2026-12-01 批次（空白条目处置方针）

- **装备/配装件名称保留原文**：gear-accessory/armour/weapon、tome、aspect、charm 的名称条目（共 5759 条）维持空白，F6「翻译物品名称」开关保持「让装备名保持英文」的状态；已翻译的条目（如 misc.json 里含钥匙名的商店消息）不删不改。繁中的 Mythic 两字名体系（见 ../mythic-names.md）简中不跟进——开关默认关闭，翻了玩家也看不到。scoped/gear.json（57 条漂浮tooltip名）与 scoped/name.json（Shiny 前缀）随此决策一并留空。
- **cosmetics.json（649 条）维持既有决定**：_meta 注明「简中暂时留空」，是否翻译由简中团队另行决策。
- **npc.json、misc.json、discovery-name.json 后置**：等简中社区对人名/地名/名牌的译法重新决策后再处理。
- 补译优先级（用户定）：① quest/ + secret/ + 技能树（ability、major-id、aspect-desc、ability-terms）② 界面类（gui、quest-ui、dungeon、raid 等）③ ingredient/material 与装备 lore。
- 翻 gear lore 时注意：Restitution 的背景叙述是自造语言谜题（见 ../mythic-names.md「刻意不翻」），简中同样留原文。

## 2026-12-02 批次（fork 工作范围定调）

- **本 fork 不做大篇幅从零翻译**。主要文本由繁中定下后，简中再根据问题修复调整（保持风格统一；翻译预算有限）。按用户 2026-12-02 的进一步澄清：优先级清单内的空白词条（quest/secret/技能树 → 界面/gui → ingredient/material/装备 lore）仍在工作范围内——**繁中侧已有翻译的参照其风格翻写，繁中侧也没有的留空不做**。
- **label.json（289 条名牌）后置**：属敌人名称等次要文本，与 npc.json、misc.json、discovery-name.json 一并等社区重新决策。
- **cosmetics.json 维持留空**：当前版本不做外观名翻译（延续 _meta 既有决定）。
- **术语审定进入下一阶段**：world-and-story.md「还没定的词」等术语问题，由简中团队手动审阅术语清单后再定，不跟随繁中自动决定。

## 2026-12-02 批次（术语文定夺，含冲突核查结论）

用户对术语审阅中提出的一组词给出定夺；简中侧已逐一核查是否存在「同一原文多处、只能生效一种译法」的冲突：

| 原文 | 定夺 | 冲突核查结论 |
|---|---|---|
| Blossom of Blades | 若冲突则统一「绽放之刃」，不冲突则维持两译名 | **无同 src 冲突**（misc 任务名行、quest-ui、章节行、对话整句的 src 各异）→ 维持现状：任务名「刃之绽放」、组织名「刃之花会」 |
| the Silent Expanse | 按地名留英文 | 现状即如此（约 30 处），无需改动 |
| Guardian of the Forest | 若冲突统一「森林守护者」，不冲突则地名留空、对话留译名 | **无冲突** → 维持现状：discovery/misc 区域提示留英文，对话译「森林守护者」 |
| the Driver | 固定 NPC 名/职业代称，译「车夫」 | 简中现状已是「车夫」（2 处），无需改动 |
| Pit of the Dead | 当普通名词翻译 | 现状已译「亡者之坑」，无需改动 |
| Ruined City | 明确是地名，留原文 | 现状留英文（1 处），无需改动 |
| Wynnic fare | 明确是专有名词，留原文 | 唯一出处 clearing-the-camps 是化译（「跟 Wynn 那边的不太一样」），维持不改 |

另：ability-terms.json 中 Explosive Trap / Explosive Traps / Bear Trap / Bear Traps 四条**已定夺留空**（用户 2026-12-02）：维持叙述中保留英文机制名的现状，模组按英文原词贴回颜色即可；同类已有译名的术语（Basaltic Trap→玄武岩陷阱等）不动。

## 2026-12-02 批次（界面/gui 类空白补译，352 条）

按「繁中已有→参照翻写」方针处理 gui / quest-ui / dungeon / raid / quest-name / lootrun / mini-quest / guild / wynntils / discovery / unsorted 共 11 个文件。要点：

- **任务/副本奖励行的装备名保留原文**（57 行，dst=src，与 gear 名留空方针一致）；非装备奖励参照繁中翻译（Cluckles 最爱的羽毛、巨魔毛发、死亡哨叶等）。
- **Eldritch Outlook 统一为「邪异瞭望台」**：语料里原有 8 处「邪异」对 1 处「诡异」（misc.json），少数派已顺手统一为多数派。
- **Witherhead 等地牢 Boss 名保留英文**（Witherhead 的肋骨，与 Hashr/Slykaar/Charon 等既有处理一致），不随繁中「凋零首」。
- **Tower of Ascension 作地名留英文**（quest-name、quest-ui 两处 dst=src，与 discovery 散文一致），不随繁中「登天之塔」。
- **Undergrowth Ruins→灌木废墟、Ice Barrows→冰之坟冢、Corrupted→腐化、Broken→损坏的、Dungeon→地牢** 等用简中既有全套，不随繁中（叢林遺跡/冰封墳塚/腐敗/毀損/地城）。（注：Dungeon／Raid／Lootrun 于 2026-12-02 晚些时候反转为保留原文，见文末批次）
- **The Breaking Point→崩溃边缘**（raid.json Quest Req 行），不随繁中「臨界點」。
- **Blossom of Blades 章节行用「刃之绽放 第一/二/三部」**（misc 既有任务名译法），不随繁中「綻放之刃」。
- 技能解锁行的技能名用技能树定译（记忆回溯/奥术过载/诱发失稳/法力风暴等），不随繁中（追憶/祕法超限/強制失衡/魔力風暴）。
- raid.json 有 8 条繁中也为空，按规则留空不做。
- 商店组合包条目的宠物/表情/帽子名留英文（cosmetics 方针），只翻框架文字。

## 2026-12-02 批次（quest/secret 空白补译，669 条）

quest/ 与 secret/ 中繁中已翻译的空白条目，按「术语替换（繁体域）→ tw2sp 转换」流程写入，另有两条繁中也为空的按规则留空。

- 替换集只收定译/无歧义项（腐敗→腐化、地城→地牢、討伐戰→副本、弓手→弓箭手、闇導士→黑暗巫师、換形者→易形者、凋零首→Witherhead、登天之塔→Tower of Ascension、詭異瞭望台→邪异瞭望台、叢林遺跡→灌木废墟、冰封墳塚→冰之坟冢 等）。
- 易歧义词不进替换集，逐条复核：Apotheosis #760/#761 的 mana 随同场景既有用法译「法力」（不改写诗意段落的其余措辞）；Rush Around the Ruins #003 的 treasure 是普通名词「宝物」，非 Loot 词条，保留。
- 繁中新增的 {c1}/{c2} 色码写法原样保留（zh_cn 既有文本同款用法约 6500 处）。
- 写入后已重跑 tools/quest-bundle.py 重建 quest-dialogue.json / secret-dialogue.json（仅 zh_cn 有 diff）。

## 2026-12-02 批次（ingredient/material/装备 lore 等，2237 条）

- **gear-accessory/armour/weapon 只填 role=desc 的 lore（1007 条）**；name 条目维持留空（装备名保留原文方针）。Restitution 的自造语 lore 随繁中留原文（dst=src）。
- **ingredient.json（978）与 material.json（136）的名称+说明全部按繁中翻写**；素材名含 Mana 时随既有惯例译「法力」（Mana Extract→法力萃取液，与 misc.json「法力药水」一致）。
- **quest.json（81）与 dialogue-choice.json（35）一并补译**；quest.json 中整行为装备名的奖励行 dst=src。
- **tw2sp 转换瑕疵清单**（后续批次沿用此排查表）：傳送→「发送」（发送门/发送滚动条→传送门/传送卷轴）、核心→「内核」、智慧→「智能」、使用者→「用户」、砲 不转换（→炮）、雷射→「激光」。本批已全面修复；Apotheosis 两条 mana 译「法力」随同场景既有用法。
- 跨档撞译统一：ingredient「Black Hole」随技能树既有译名作「黑洞」（不取繁中「引力黑洞」）。

## 2026-12-02 批次（术语审阅定稿 + Dungeon/Raid/Lootrun 反转）

- 术语审阅清单（terminology-review.md）全部审完：第一、二节（新技能名 7 个、撞名改名 10 组、一名两译 8 项）与第三节上半（6 个世界观词）全部确认，已收录进 GLOSSARY.zh-cn.md。
- **Dungeon／Raid／Lootrun 改为保留原文、不做翻译**（推翻 2026-10-24 的 Lootrun→掠夺长征 定案与既有 地牢／副本 译法）。全语料已同步：地牢→Dungeon 170 处、副本→Raid 158 处、掠夺长征→Lootrun 461 处，共 789 处、21 个文件（CJK 与英文间补空格；quest/secret 改动后已重建 bundle）。
- 一般语意的 raid／assault 仍译「突袭」，不受影响。
- ability-terms 的 4 条陷阱术语（Explosive Trap/Bear Trap 及复数）定夺为**留空**，叙述维持英文。
