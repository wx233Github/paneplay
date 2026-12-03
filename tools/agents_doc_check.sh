#!/usr/bin/env bash
# 文档-代码一致性检查：AGENTS.md 及下沉明细里点名的东西必须真的还存在。
#
# 为什么需要：审查发现的失效条目（缓冲值写成已废的 50s、已删的「打点」、
# 已删的测试被当作现役门、主语丢失的残句）没有任何机制能自动发现，只能靠人翻代码比对。
# 本脚本把「能机器判的那部分」固化下来：每类都对应一次真实踩过的坑。
#
# 用法：tools/agents_doc_check.sh [AGENTS.md 路径]
# 检查对象 = 根 AGENTS.md + DOCS 数组里的下沉明细（docs/rules-*.md）；新增下沉文件须加进 DOCS。
# 退出码：0 = 全部通过；1 = 有失效项（逐条打印）。

set -uo pipefail

DOC=${1:-AGENTS.md}
cd "$(dirname "$0")/.." || exit 2
ALLOW=tools/agents_doc_allowlist.txt
# 下沉明细：约束按主题拆到 docs/ 后，全部检查必须对「整套文档」生效，
# 否则拆出去的那半再也无人校验（「未读 = 不生效」不该变成「未读 = 没人查」）。
DOCS=("$DOC" docs/rules-playback.md docs/rules-ui.md docs/rules-player.md docs/rules-diagnostics.md docs/rules-build.md docs/rules-test.md)
fail=0
pass=0

bad() { printf '\342\235\214 %s\n' "$*"; fail=$((fail + 1)); }
ok() { pass=$((pass + 1)); }

[ -f "$DOC" ] || { echo "找不到 $DOC"; exit 2; }
for d in "${DOCS[@]}"; do [ -f "$d" ] || { echo "找不到下沉文档 $d"; exit 2; }; done

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
# ── 1. 文档点名的测试类必须存在 ────────────────────────────────
# 坑：StepHoldFeedbackTest 被合并删除后，文档仍把它写成现役出图门。
# 判据：Java/Kotlin 类名（大写开头）且以 Test 结尾——`testDebugUnitTest` 这类 Gradle 任务名不是类。
# 存在性用「文件同名」或「任意文件里声明了 class X」两种（SettingsDialogTallLayoutTest 与
# SettingsDialogLayoutTest 同文件，按文件名判会假红）。
while read -r t; do
    [ -z "$t" ] && continue
    # 源码语言两种都扫：media/ts/ 下的杜比视界 fork 是 .java（逐字对齐 media3 上游），
    # 只扫 .kt 会把它们当成「不存在的类」（2026-09-21 踩过）。
    if find app/src -name "$t.kt" -o -name "$t.java" | grep -q .; then continue; fi
    if grep -rqE "class[[:space:]]+$t\b" --include=*.kt --include=*.java app/src; then continue; fi
    if [ -f "$ALLOW" ] && grep -qxF "$t" "$ALLOW"; then continue; fi   # 已删测试的回顾性引用走白名单
    bad "文档引用的测试不存在：$t"
done < <(cat "${DOCS[@]}" | grep -oE '`[A-Z][A-Za-z0-9_]*Test`'  | tr -d '`' | sort -u)

# ── 2. 反引号里的标识符必须能在源码里找到 ─────────────────────
# 白名单放外部工具/系统名/Gradle 配置等本就不在 app/src 的东西。
cat "${DOCS[@]}" | grep -oE '`[A-Za-z_][A-Za-z0-9_.]{2,}`'  | tr -d '`' | sort -u > "$tmp/doc_ids"
grep -rhoE '[A-Za-z_][A-Za-z0-9_]*' --include=*.kt --include=*.java app/src | sort -u > "$tmp/code_ids"
if [ -f "$ALLOW" ]; then
    grep -vE '^\s*(#|$)' "$ALLOW" | sed 's/[[:space:]]*#.*//' | grep -vE '^\s*$' | sort -u > "$tmp/allow" || true
else
    : > "$tmp/allow"
fi
while read -r ident; do
    [ -z "$ident" ] && continue
    # 提交号：用 git 校验它真的存在（文档里的历史引用不该指向空气）
    if printf '%s' "$ident" | grep -qE '^[0-9a-f]{7,40}$'; then
        git cat-file -e "$ident^{commit}" 2>/dev/null || bad "文档引用的提交号不存在：$ident"
        continue
    fi
    # 「A.B」形式：A 与 B 任一段在源码里出现即算命中（大多是 API 点号写法）
    if printf '%s' "$ident" | grep -q '\.'; then
        hit=0
        while IFS= read -r seg; do
            [ -z "$seg" ] && continue
            grep -qxF "$seg" "$tmp/code_ids" && hit=1
        done < <(printf '%s\n' "$ident" | tr '.' '\n')
        [ "$hit" = 1 ] && continue
    fi
    grep -qxF "$ident" "$tmp/allow" && { ok; continue; }
    bad "文档引用但源码里找不到：$ident（确属外部名就加进 $ALLOW）"
done < <(comm -23 "$tmp/doc_ids" "$tmp/code_ids")

# ── 3. 常量对照：文档写的值必须与代码一致 ─────────────────────
# 每行 = 说明|文档里应出现 | 代码文件 | 代码里应出现的正则（ERE，grep -E）。
# 坑：「缓冲 10s／50s」在代码早已统一成 10s/10s 后仍在文档里躺了一天。
while IFS='|' read -r label docpat file codepat; do
    [ -z "${label// }" ] && continue
    case "$label" in \#*) continue ;; esac
    grep -qE "$docpat" "${DOCS[@]}" || bad "常量[$label]：文档里找不到「$docpat」"
    grep -qE "$codepat" "app/src/main/java/com/paneplay/$file" \
        || bad "常量[$label]：$file 里找不到「$codepat」"
    ok
done <<'TABLE'
# 注意：移动文件后这里的路径要跟着改（比如 SURFACE_WARM_TIMEOUT_MS 随返回预测动效搬到 navigation/）
缓冲 min/max|10s／10s|MainActivityPlayers.kt|setBufferDurationsMs\(10_000, 10_000
目标缓冲字节|16MB/路|MainActivityPlayers.kt|setTargetBufferBytes\(16 \* 1024 \* 1024\)
加载检查间隔|32KB|MainActivityPlayers.kt|setContinueLoadingCheckIntervalBytes\(32 \* 1024\)
帧率跟随关闭|VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF|MainActivityPlayers.kt|setVideoChangeFrameRateStrategy\(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF\)
音频改速|setEnableAudioOutputPlaybackParameters\(false\)|playback/DecoderMode.kt|setEnableAudioOutputPlaybackParameters\(false\)
纠偏进阈|120ms|playback/SyncCorrection.kt|ENTER_CORRECTION_MS = 120L
纠偏出阈|40ms|playback/SyncCorrection.kt|EXIT_CORRECTION_MS = 40L
改速驻留|700ms|playback/PlaybackCoordinator.kt|DRIFT_SPEED_DWELL_MS = 700L
退避窗口|10s 窗口|playback/PlaybackCoordinator.kt|RESEEK_BACKOFF_WINDOW_MS = 10_000L
退避次数|≥ 3 次|playback/PlaybackCoordinator.kt|RESEEK_BACKOFF_STREAK = 3
退避冷却|30 秒|playback/PlaybackCoordinator.kt|RESEEK_BACKOFF_COOLDOWN_MS = 30_000L
日志环形容量|CAP=2000|diagnostics/RuntimeLog.kt|const val CAP = 2000
标识层水平内缩|OverlayHorizontalInset = 10.dp|feature/compare/CompareOverlays.kt|OverlayHorizontalInset = 10.dp
性能条上提量|PerformanceStripOverlapOffset = \(-11\).dp|feature/compare/CompareOverlays.kt|PerformanceStripOverlapOffset = \(-11\).dp
工具条胶囊宽上限|宽屏上限 560dp|feature/compare/CompareToolbar.kt|ToolbarCapsuleMaxWidth = 560.dp
设置页宽上限|限宽 640dp|ui/theme/SettingsDialog.kt|coerceAtMost\(640.dp\)
设置页段间距|段间距 2dp|ui/theme/SettingsDialog.kt|spacedBy\(2.dp\)
设置页段内边距|padding\(horizontal = 16.dp, vertical = 12.dp\)|ui/theme/SettingsDialog.kt|vertical = 12.dp
色调数量|每行 4 个圆形色点|ui/theme/PaletteSwatch.kt|ToneDotColumns = 4
设置页色点尺寸|44dp 圆点|ui/theme/PaletteSwatch.kt|ToneDotSize = 44\.dp
返回预热超时|250ms|navigation/PredictiveBackMotion.kt|SURFACE_WARM_TIMEOUT_MS = 250L
TABLE

# ── 4. 黑名单：文档里不得再出现已删除的符号（防止叙事回流） ────
# 判据：出现在「已删/移除/废弃/作废/不再/历史上」这类叙述里的算合法回顾；
# 没有任何删除措辞、直接当作现役来用的才算失效（StepHoldFeedbackTest 被当成现役出图门就是这个形态）。
DELETED_RE='已删|删除|移除|废弃|作废|不再|历史上|曾经的'
while read -r sym; do
    [ -z "$sym" ] && continue
    hits=$(grep -nHF "$sym" "${DOCS[@]}" | grep -vE "$DELETED_RE" || true)
    if [ -n "$hits" ]; then
        while IFS= read -r line; do
            bad "文档把已删除的符号当现役引用：$sym → $(printf '%s' "$line" | cut -c1-100)"
        done <<< "$hits"
    fi
done <<'BLACKLIST'
markRuntimeLog
navigatingLabel
navigating =
SingleSourceControls
StepHoldFeedbackTest
BufferingStats
bufferingStats
StatLine
metadataLabel
toolbarBottomPx
leadingDetached
onResetPerformance
audioSourceAfterReferenceChange
holdNavigationMode
holdIsFastForward
DolbyVisionFormatRewriter
BLACKLIST

# ── 4. 方案存档（docs/plans/）：只查「会让人照抄出跑不通命令」的两类 ──
# 为什么不整份纳入 DOCS：史书里的历史读数、已删符号、当时的行号都是正常记述，
# 全量标识符检查会大面积误报。只挂这两类——它们的共同后果是命令跑不通。
# 先剥删除线（波浪线对）与 HTML 注释：被显式标注为已废弃的历史命令不算现役引用，
# 与源码门「先剥注释再判」是同一条纪律。
PLANS=docs/plans
plans_txt="$tmp/plans.txt"
: > "$plans_txt"
if [ -d "$PLANS" ]; then
    for f in "$PLANS"/*.md; do
        [ -f "$f" ] || continue
        sed -E 's/~~[^~]*~~//g; s/<!--[^>]*-->//g' "$f" >> "$plans_txt"
    done
fi

# 4a. 已废弃的 Gradle 任务不得以可执行形式出现
# 坑：testQuickUnitTest 废弃后，plans 里的验收步骤仍写着它，照抄会跑到废弃任务上。
for dep in testQuickUnitTest; do
    if grep -qE "gradlew[^|]*${dep}" "$plans_txt"; then
        bad "plans/ 以现役形式引用已废弃任务：$dep（现行用 testDebugUnitTest）"
    fi
done

# 4b. plans/ 点名的测试类必须存在（判据与第 1 段一致，含白名单兜底）
while read -r t; do
    [ -z "$t" ] && continue
    if find app/src -name "$t.kt" -o -name "$t.java" | grep -q .; then continue; fi
    if grep -rqE "class[[:space:]]+$t\b" --include=*.kt --include=*.java app/src; then continue; fi
    if [ -f "$ALLOW" ] && grep -qxF "$t" "$ALLOW"; then continue; fi
    bad "plans/ 引用的测试不存在：$t"
done < <(grep -oE '`[A-Z][A-Za-z0-9_]*Test`' "$plans_txt" | tr -d '`' | sort -u)

# 体积门（软提示，不参与 fail）：150 行是注意力预算的经验值，超了 agent 注意力会稀释。
# 只算常驻根文件；下沉明细不进常驻，但它过大意味着「一次触发的必读量」没降下来，故单独提示。
BYTES=$(wc -c < "$DOC")
LINES=$(wc -l < "$DOC")
DETAIL_BYTES=$(cat "${DOCS[@]:1}" | wc -c)
# ── 散文里的数字：AGENTS 写「N 枚源码扫描门」，N 必须等于实测 ──
# 坑：2026-12-02 审计发现正文写 48、实测 52（拆文件后没人回头改），而数字不受任何检查约束。
N_SCAN=$(grep -rl "src/main" --include='*Test.kt' app/src/test 2>/dev/null | xargs -r grep -l "readText()" 2>/dev/null | wc -l | tr -d ' ')
DOC_SCAN=$(grep -oE '[0-9]+ 枚源码扫描门' "$DOC" | head -1 | grep -oE '^[0-9]+')
if [ -n "$DOC_SCAN" ]; then
    if [ "$DOC_SCAN" = "$N_SCAN" ]; then
        ok
    else
        bad "「$DOC_SCAN 枚源码扫描门」与实测 $N_SCAN 枚不符（读 src/main 且读文件的测试类）"
    fi
fi

if [ "$LINES" -gt 150 ]; then
    printf '提示：根文件 %s 行 / %s B（建议 ≤150 行）——审核有没有「史书」混进来，而非删判据\n' "$LINES" "$BYTES"
fi
printf 'ℹ 常驻根 %s 行 / %s B；下沉明细 %s B（按主题按需读）\n' "$LINES" "$BYTES" "$DETAIL_BYTES"

if [ "$fail" -eq 0 ]; then
    echo "OK：AGENTS.md 与代码一致（$pass 项检查通过）"
    exit 0
fi
echo "———"
echo "共 $fail 项待修（$pass 项通过）"
exit 1
