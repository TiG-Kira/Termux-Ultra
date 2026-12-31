#!/system/bin/sh
# ============================================================================
# VorteX Guard Engine Hook — v24
#
# v24 支持服务端 notice 提示（常用 shell 配置文件自动清理恶意行后放行时展示）
# v23 修复 ~/test.sh、$HOME/test.sh、source/dot、前缀执行器等脚本执行漏拦：
#   - 新增纯 bash 首命令词预筛，只对真正的脚本执行/块设备重定向/前缀危险命令发 TCP
#   - 普通日常命令 (ls/git/cd/vim/echo...) 走最短路，零外部进程、零额外 IO
#   - CHECK_SCRIPT 附带 shell PWD/PATH，服务端据此解析 ~、相对路径与 PATH 脚本
#
# trap 设计原则:
#   1. 开头立刻 shopt -u extdebug → PROMPT_COMMAND 永远不被拦截
#   2. 白名单 (vge_*, _omb_*, shopt, trap) 直接 return 0
#   3. 只检测真正的脚本执行（路径/解释器/source/前缀执行器）与块设备重定向
#   4. TCP 在子 shell 里做 (已证明安全)
#   5. 超时自动放行（v22 延长到 200s，给用户跳过验证留足时间）
#   6. precmd 兜底关 extdebug (如果 DENY 后泄漏)
# ============================================================================

if [ -n "$__VGE_LOADED" ]; then
    return 0 2>/dev/null || exit 0
fi
__VGE_LOADED=1

PORT_FILE="${TERMUX_SECURITY_PORT_FILE:-/data/data/com.termux/files/sock/termux-security.port}"
__VGE_LOG="${HOME}/.tas-debug.log"

vge_dlog() {
    { printf '%s %s\n' "${EPOCHSECONDS:-$SECONDS}" "$*" >>"$__VGE_LOG"; } 2>/dev/null
}

vge_log() {
    case "$-" in
        *i*) printf '[VGE] %s\n' "$*" ;;
    esac
}

vge_log "Loading VorteX Guard Engine (v24)..."

# ============================================================================
# TCP 通信 — 放在子 shell 里, 父进程零 fd 操作!
# ============================================================================
vge_call() {
    local method="$1"; shift
    local port
    port=$(cat "$PORT_FILE" 2>/dev/null) || { vge_RESULT="ALLOW"; vge_ERROR="no-port-file"; return 0; }
    [ -z "$port" ] && { vge_RESULT="ALLOW"; vge_ERROR="empty-port"; return 0; }

    # 超时设计：必须 ≥ 服务端 AgentScriptJudge 硬超时 + 二次确认窗口
    #   CHECK_CMD  → 不走 Agent，仅本地检测 + 弹窗确认 ≈ 30s，给 90s 足够
    #   CHECK_SCRIPT → 正常脚本服务端硬超时 120s、长脚本/混淆脚本 180s，
    #                  加二次确认最多 25s + 15s TCP 余量 → 统一给 200s
    # nc -w 是 read timeout：服务端返回得早，nc 自然读完 END 就 break；
    # 只有服务端异常卡死（用户手动跳过也能在 25s 内出结果）才会落到这个兜底
    local timeout=90
    [ "$method" = "CHECK_SCRIPT" ] && timeout=200

    local __resp
    __resp=$(
        (
            local req="$method"
            local line
            for line in "$@"; do req="${req}"$'\n'"${line}"; done
            req="${req}"$'\n'"END"$'\n'

            if command -v nc >/dev/null 2>&1; then
                printf '%s' "$req" | nc -w "$timeout" 127.0.0.1 "$port" 2>/dev/null
            elif [ -n "$BASH_VERSION" ]; then
                if exec 3<>/dev/tcp/127.0.0.1/$port 2>/dev/null; then
                    printf '%s' "$req" >&3
                    local count=0
                    while [ $count -lt 10 ] && IFS= read -t "$timeout" -r line <&3; do
                        count=$((count+1))
                        printf '%s\n' "$line"
                        [ "$line" = "END" ] && break
                    done
                    exec 3<>/dev/null 2>/dev/null
                else
                    printf 'CONNECT_FAILED\n'
                fi
            fi
        ) 2>/dev/null
    ) || __resp=""

    local done=0
    case "$__resp" in *"END"*) done=1 ;; esac
    vge_REASON=""
    vge_ERROR=""
    vge_NOTICE=""

    if [ "$done" -ne 1 ]; then
        local first
        first=$(printf '%s\n' "$__resp" | sed '/^$/d' | head -n1)
        case "$first" in ALLOW|DENY) vge_RESULT="$first" ;; CONNECT_FAILED) vge_RESULT="ALLOW"; vge_ERROR="connect-failed" ;; *) vge_RESULT="ALLOW" ;; esac
        [ -z "$vge_ERROR" ] && vge_ERROR="incomplete done=$done first=[$first]"
        return 0
    fi
    __resp="${__resp#$'\n'}"
    vge_RESULT=$(printf '%s\n' "$__resp" | head -n1)
    vge_REASON=$(printf '%s\n' "$__resp" | grep -E '^reason=' | head -n1 | sed 's/^reason=//')
    vge_ERROR=$(printf '%s\n' "$__resp" | grep -E '^error=' | head -n1 | sed 's/^error=//')
    vge_NOTICE=$(printf '%s\n' "$__resp" | grep -E '^notice=' | head -n1 | sed 's/^notice=//')
}

# ============================================================================
# 检测入口
# ============================================================================
vge_check_and_block() {
    local cmd="$1"
    local method="${2:-}"
    if [ -z "$method" ]; then
        local __first="${cmd%%[[:space:]]*}"
        case "$__first" in
            bash|sh|zsh|ksh|dash|fish|source|.|/*|./*|../*|~/*|\$HOME/*|\${HOME}/*|\$PWD/*|\${PWD}/*)
                method="CHECK_SCRIPT" ;;
            *)
                case "$cmd" in
                    *.sh*|*.bash*|*.zsh*|*.ksh*|*.dash*|*.fish*) method="CHECK_SCRIPT" ;;
                    *) method="CHECK_CMD" ;;
                esac ;;
        esac
    fi
    vge_dlog "check: method=$method cmd=[${cmd:0:100}]"
    if [ "$method" = "CHECK_SCRIPT" ]; then
        # body: command / 空 path / 空 content / shell PWD / shell PATH
        # 空占位保持协议向后兼容：服务端解析路径后按真实 cwd / ~ / PATH 查找并读取内容
        vge_call "$method" "$cmd" "" "" "${PWD:-$HOME}" "${PATH:-}"
    else
        vge_call "$method" "$cmd"
    fi
    vge_dlog "check: result=$vge_RESULT reason=[${vge_REASON:0:100}] error=[$vge_ERROR] notice=[${vge_NOTICE:0:100}]"
    if [ "$vge_RESULT" = "DENY" ]; then
        printf '\n[VorteX Guard] BLOCKED: %s\n' "$cmd"
        [ -n "$vge_REASON" ] && printf '[VorteX Guard] reason: %s\n' "$vge_REASON"
        printf '\n'
        return 1
    fi
    if [ -n "$vge_NOTICE" ]; then
        printf '\n[VorteX Guard] %s\n\n' "$vge_NOTICE"
    fi
    if [ -n "$vge_ERROR" ]; then
        printf '\n[VorteX Guard] 检测异常（已自动放行）: %s\n' "$vge_ERROR"
    fi
    return 0
}

# ============================================================================
# 函数覆盖
# ============================================================================
# rm 是否必须送检测端:
#   1) 带递归开关 (-r / -R / 组合形式如 -rf / -fr, 或 --recursive / --no-preserve-root)
#   2) 删除目标是绝对路径 (/ 或 /xxx)
#
# 旧实现是一张固定组合的 case 表, 只认 "-rf /" "-fr /" "-f -r /" "-r -f /"
# "--no-preserve-root" "-rf /*", 于是 `rm -r /`、`rm -R /*`、`rm -rf /etc`
# 全部落到 *) 分支原样执行 —— 而 RiskCommandDetector 的 RM_RF_ROOT 规则本来
# 正好能匹配这些形式, 只是 hook 压根没把命令发出去。
#
# 宁可多送一次检测：误送只会多一次本地 TCP 往返（毫秒级），漏送是直接放行。
__VGE_rm_dangerous() {
    local __arg __rec=0
    for __arg in "$@"; do
        case "$__arg" in
            --recursive|--no-preserve-root) __rec=1 ;;
            -[a-zA-Z]*) case "$__arg" in *r*|*R*) __rec=1 ;; esac ;;
            /*|/) return 0 ;;
        esac
    done
    [ "$__rec" = 1 ]
}

# 剥离 env / nohup / xargs / busybox 等前缀执行器, 结果写入 __VGE_STRIPPED。
#
# 为什么需要: 函数覆盖只对「裸命令名」生效。`env rm -rf /` 里的 rm 是 env 从 PATH
# 里重新查出来的真二进制, 不走我们的 rm 函数; DEBUG trap 那边它既不是 ./ ../ /*
# 开头、也没有块设备重定向, 同样直接放行。常见的前缀还有 nohup / xargs / nice /
# setsid / stdbuf / timeout / time / busybox / eval / command / exec / strace。
__VGE_STRIPPED=
__VGE_strip_prefix() {
    local __rest="$1" __tok __pfx
    while [ -n "$__rest" ]; do
        __rest=${__rest#"${__rest%%[![:space:]]*}"}
        __tok=${__rest%%[[:space:]]*}
        [ -z "$__tok" ] && break
        case "$__tok" in
            env|nohup|nice|setsid|stdbuf|timeout|time|xargs|busybox|eval|command|exec|watch|strace|sudo|doas|pkexec) ;;
            *) break ;;
        esac
        __pfx="$__tok"
        if [ "$__tok" = "$__rest" ]; then __rest=""; break; fi
        __rest=${__rest#"$__tok"}
        # 再吃掉前缀执行器自身的选项与 VAR=value 赋值
        while :; do
            __rest=${__rest#"${__rest%%[![:space:]]*}"}
            [ -z "$__rest" ] && break
            __tok=${__rest%%[[:space:]]*}
            case "$__tok" in
                -u|-g|-C|-p|-h|-r|-t|-o|-e|-n|-s)
                    # 选项带一个参数（sudo -u root / nice -n 5 / timeout -s KILL / strace -o file）
                    __rest=${__rest#"$__tok"}
                    __rest=${__rest#"${__rest%%[![:space:]]*}"}
                    if [ -n "$__rest" ]; then
                        __tok=${__rest%%[[:space:]]*}
                        __rest=${__rest#"$__tok"}
                    fi ;;
                -*)
                    __rest=${__rest#"$__tok"} ;;
                *=*)
                    case "${__tok%%=*}" in
                        ''|*[!A-Za-z0-9_]*) break ;;
                    esac
                    __rest=${__rest#"$__tok"} ;;
                *)
                    break ;;
            esac
        done
        # timeout 的 DURATION 位置参数
        if [ "$__pfx" = "timeout" ] && [ -n "$__rest" ]; then
            __rest=${__rest#"${__rest%%[![:space:]]*}"}
            __tok=${__rest%%[[:space:]]*}
            case "$__tok" in
                [0-9]*) __rest=${__rest#"$__tok"} ;;
            esac
        fi
    done
    __rest=${__rest#"${__rest%%[![:space:]]*}"}
    __VGE_STRIPPED="$__rest"
}

__VGE_wrap() {
    local __fn="$1"; shift
    local __full="$__fn"
    [ $# -gt 0 ] && __full="$__fn $*"

    case "$__fn" in
        bash|sh|zsh|ksh|dash|fish)
            if [ -z "${__VGE_READY:-}" ]; then
                vge_dlog "init-pass (shell): [${__full:0:60}]"
                command "$__fn" "$@"
                return $?
            fi
            ;;
        rm)
            if ! __VGE_rm_dangerous "$@"; then
                command rm "$@"
                return $?
            fi
            ;;
        chmod)
            case "$*" in
                *"-R 777 /"*|*"-R 777 /*"*|*"777 /"*) ;;
                *) command chmod "$@"; return $? ;;
            esac
            ;;
        su|sudo|pkexec|doas|dd|mkswap|fdisk|sfdisk|setprop|\
        mkfs|mkfs.ext2|mkfs.ext3|mkfs.ext4|mkfs.f2fs|mkfs.vfat|mkfs.exfat|\
        shutdown|reboot|poweroff|halt)
            ;;
        *)
            command "$__fn" "$@"
            return $? ;;
    esac

    vge_check_and_block "$__full"
    [ "$vge_RESULT" = "DENY" ] && return 1
    command "$__fn" "$@"
}

# 说明: 这张表必须与 RiskCommandDetector 中的规则对齐, 否则检测端有规则、
# shell 端却不投递, 规则形同虚设。补齐了原先缺失的分区/擦除/加密/内核模块
# 与其余 mkfs 变体（parted / cfdisk / gdisk / sgdisk / wipefs / shred /
# cryptsetup / mkfs.xfs / mkfs.btrfs / mkfs.ntfs / insmod / rmmod / modprobe 等）。
for __f in su sudo pkexec doas dd mkswap fdisk sfdisk setprop \
           mkfs mkfs.ext2 mkfs.ext3 mkfs.ext4 mkfs.f2fs mkfs.vfat mkfs.exfat \
           mkfs.fat mkfs.ntfs mkfs.xfs mkfs.btrfs mkfs.zfs mke2fs newfs_msdos \
           parted cfdisk gdisk sgdisk wipefs shred cryptsetup \
           insmod rmmod modprobe \
           shutdown reboot poweroff halt rm chmod \
           bash sh zsh ksh dash fish; do
    eval "${__f}() { __VGE_wrap ${__f} \"\$@\"; }"
done
unset __f

# ============================================================================
# DEBUG trap — 拦截 ./script.sh (直接 exec, 不走 shell 命令)
#
# 关键安全设计:
#   1. 开头立刻 shopt -u extdebug → PROMPT_COMMAND 永远不被拦截
#   2. 递归保护 __VGE_IN_TRAP → 防止重入
#   3. 白名单直接 return 0 → OMB/我们自己的函数不被干扰
#   4. 只预筛真正的脚本执行 / 块设备重定向 / 前缀执行器 → 日常命令零额外开销
#   5. TCP 在子 shell 里做 → 父进程零 fd 改动
#   6. DENY 时才临时开 extdebug + return 1 → 只为让 bash 跳过命令
# ============================================================================
if [ -n "$BASH_VERSION" ]; then
    vge_trap_debug() {
        # 1. 递归保护
        [ -n "${__VGE_IN_TRAP:-}" ] && return 0
        __VGE_IN_TRAP=1

        # 2. 立刻关 extdebug — 绝对保证 PROMPT_COMMAND 不被拦截
        shopt -u extdebug 2>/dev/null

        local __cmd="$BASH_COMMAND"
        [ -z "$__cmd" ] && { __VGE_IN_TRAP=; return 0; }

        # 3. 白名单 — 直接放行
        case "$__cmd" in
            vge_*|__VGE_*|__VGE_*|_omb_*|_omz_*|__bp_*\
            |trap\ *DEBUG*|trap\ *-p*\
            |shopt\ *extdebug*|shopt\ *-s*\ |shopt\ *-u*\
            |builtin\ *)
                __VGE_IN_TRAP=; return 0 ;;
        esac

        # 4. 候选命令纯 bash 预筛（零 fork、零 IO）
        #    提取首命令词，跳过前置 VAR=value 赋值；普通命令 (ls/git/vim/cd/echo)
        #    只走几次参数展开和 case 匹配，绝不发 TCP，保证日常使用不卡顿。
        __vge_scan="$__cmd"
        __vge_tok=""
        while :; do
            __vge_scan=${__vge_scan#"${__vge_scan%%[![:space:]]*}"}
            [ -z "$__vge_scan" ] && break
            __vge_tok=${__vge_scan%%[[:space:]]*}
            case "$__vge_tok" in
                [A-Za-z_]*=*)
                    case "${__vge_tok%%=*}" in
                        ''|*[!A-Za-z0-9_]*) break ;;
                    esac
                    if [ "$__vge_tok" = "$__vge_scan" ]; then break; fi
                    __vge_scan=${__vge_scan#"$__vge_tok"}
                    continue ;;
            esac
            break
        done
        [ -z "$__vge_tok" ] && { __VGE_IN_TRAP=; return 0; }

        # 重载自身安全 hook 不送检测（避免 Agent 误判安全脚本）
        case "$__cmd" in
            source\ *termux-security-hook.sh*|.\ *termux-security-hook.sh*)
                __VGE_IN_TRAP=; return 0 ;;
        esac

        __vge_word="$__vge_tok"
        case "$__vge_word" in
            \"*\"|\'*\') __vge_word=${__vge_word#?}; __vge_word=${__vge_word%?} ;;
        esac

        # 检测范围：
        #   a) 真正执行脚本（直接路径/脚本名、source/dot、shell 解释器由函数包装处理）
        #   b) 重定向写入块设备（> /dev/sdX、>> /dev/nvme0n1 ...）
        #   c) 前缀执行器 (env/nohup/xargs/busybox/command/exec/sudo...) 包裹的危险命令或脚本
        #   其余交互命令一律放行，不做任何外部进程/网络操作。
        __vge_check=0
        __vge_script=0

        #   a) 脚本执行候选：路径命令 (./ ../ / ~/ $HOME/ 含 /)、.sh 等后缀、source / .
        case "$__vge_word" in
            source|.) __vge_script=1 ;;
            /*|./*|../*|~/*|\$HOME/*|\$\{HOME\}/*|\$PWD/*|\$\{PWD\}/*|*/*) __vge_script=1 ;;
            *.sh|*.bash|*.zsh|*.ksh|*.dash|*.fish) __vge_script=1 ;;
        esac

        #   b/c) 前缀执行器：先剥离前缀再按实际命令判断（只对可能脚本/危险命令的前缀触发）
        if [ "$__vge_check" = 0 ] && [ "$__vge_script" = 0 ]; then
            case "$__vge_word" in
                env|nohup|nice|setsid|stdbuf|timeout|time|xargs|busybox|eval|command|exec|watch|strace|sudo|doas|pkexec)
                    __VGE_strip_prefix "$__cmd"
                    __vge_word=${__VGE_STRIPPED%%[[:space:]]*}
                    case "$__vge_word" in
                        \"*\"|\'*\') __vge_word=${__vge_word#?}; __vge_word=${__vge_word%?} ;;
                    esac
                    case "$__vge_word" in
                        rm|mv|chmod|chown|su|sudo|pkexec|doas|dd|mkswap|setprop\
                        |mkfs|mkfs.*|newfs_msdos|fdisk|sfdisk|cfdisk|gdisk|sgdisk|parted\
                        |wipefs|shred|cryptsetup|insmod|rmmod|modprobe\
                        |shutdown|reboot|poweroff|halt)
                            __vge_check=1 ;;
                        source|.|/*|./*|../*|~/*|\$HOME/*|\$\{HOME\}/*|\$PWD/*|\$\{PWD\}/*|*/*\
                        |*.sh|*.bash|*.zsh|*.ksh|*.dash|*.fish\
                        |bash|sh|zsh|ksh|dash|fish)
                            __vge_check=1; __vge_script=1 ;;
                    esac ;;
            esac
        fi

        #   d) 重定向写入块设备（> /dev/sdX、>> /dev/nvme0n1 ...）
        #      先看原命令是否真的出现块设备路径，日常命令 (2>/dev/null 等) 不做去空白替换。
        if [ "$__vge_check" = 0 ] && [ "$__vge_script" = 0 ]; then
            case "$__cmd" in
                *"/dev/sd"*|*"/dev/nvme"*|*"/dev/mmcblk"*|*"/dev/loop"*\
                |*"/dev/ram"*|*"/dev/zram"*|*"/dev/vd"*|*"/dev/xvd"*|*"/dev/blk"*)
                    __vge_nosp=${__cmd//[[:space:]]/}
                    case "$__vge_nosp" in
                        *\>/dev/sd*|*\>/dev/nvme*|*\>/dev/mmcblk*|*\>/dev/loop*\
                        |*\>/dev/ram*|*\>/dev/zram*|*\>/dev/vd*|*\>/dev/xvd*|*\>/dev/blk*)
                            __vge_check=1 ;;
                        */dev/sd*|*/dev/nvme*|*/dev/mmcblk*|*/dev/loop*\
                        |*/dev/ram*|*/dev/zram*|*/dev/vd*|*/dev/xvd*|*/dev/blk*)
                            case "$__vge_nosp" in
                                *">"*) __vge_check=1 ;;
                            esac ;;
                    esac ;;
            esac
        fi

        #   e) 其余命令放行 —— 日常使用最短路
        if [ "$__vge_check" = 0 ] && [ "$__vge_script" = 0 ]; then
            __VGE_IN_TRAP=
            return 0
        fi

        # 5. 子 shell TCP (安全!)
        if [ "$__vge_script" = 1 ]; then
            vge_check_and_block "$__cmd" "CHECK_SCRIPT"
        else
            vge_check_and_block "$__cmd"
        fi

        if [ "$vge_RESULT" = "DENY" ]; then
            # 6. DENY: 临时开 extdebug + return 1 → bash 跳过命令
            shopt -s extdebug 2>/dev/null
            __VGE_IN_TRAP=
            return 1
        fi

        __VGE_IN_TRAP=
        return 0
    }

    # 链式 trap: 保留原 DEBUG trap handler
    __VGE_orig_debug=$(trap -p DEBUG 2>/dev/null | sed 's/^trap -- //' | sed 's/ DEBUG$//')
    if [ -n "$__VGE_orig_debug" ]; then
        # 先执行原 handler, 再执行我们的检测逻辑
        # 注意: vge_trap_debug 函数体已经包含检测逻辑, 链式时不需要再 eval 原 handler
        # 因为我们用 trap 'vge_trap_debug' DEBUG 覆盖了之前的 trap
        # 原 handler 的函数名如果是 _omb_xxx 之类, 会被我们的白名单跳过
        vge_dlog "trap: orig DEBUG handler exists: ${__VGE_orig_debug:0:60}"
    fi
    trap 'vge_trap_debug' DEBUG
    vge_dlog "trap: DEBUG installed (orig=[${__VGE_orig_debug:0:40}])"
fi

# ============================================================================
# precmd 兜底关 extdebug — 防止 DENY 后 extdebug 泄漏到 PROMPT_COMMAND
# ============================================================================
__VGE_precmd_hook() {
    shopt -u extdebug 2>/dev/null
}

if [ -n "$BASH_VERSION" ]; then
    # OMB 模式: 往 OMB precmd 数组里注册
    if [ -n "${_omb_original_precmd_functions:-}" ]; then
        case "${_omb_original_precmd_functions[*]}" in
            *__VGE_precmd_hook*) ;;
            *) _omb_original_precmd_functions+=(__VGE_precmd_hook) ;;
        esac
        vge_dlog "precmd: registered via OMB array"
    else
        # fallback: PROMPT_COMMAND 追加
        case "${PROMPT_COMMAND:-}" in
            *__VGE_precmd_hook*) ;;
            *)
                if [ -n "$PROMPT_COMMAND" ]; then
                    PROMPT_COMMAND="${PROMPT_COMMAND}; __VGE_precmd_hook"
                else
                    PROMPT_COMMAND="__VGE_precmd_hook"
                fi
                export PROMPT_COMMAND
                vge_dlog "precmd: registered via PROMPT_COMMAND"
                ;;
        esac
    fi
fi

# 标记初始化完成
__VGE_READY=1
export __VGE_READY

vge_log "Security module active (v24, trap + sub-shell TCP)."
vge_dlog "init-done"
