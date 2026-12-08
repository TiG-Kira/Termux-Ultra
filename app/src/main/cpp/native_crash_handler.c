/*
 * Native crash handler for Termux Ultra.
 *
 * Intercepts fatal signals (SIGSEGV, SIGABRT, SIGBUS, SIGFPE, SIGILL), writes
 * crash info (signal, fault address, timestamp, /proc/self/maps) to crash_log.md
 * (async-signal-safe, path delivered from Java at setup time), then restores
 * the default disposition and re-raises so the system tombstone is generated.
 * NO JNI happens inside the handler — on Android 16 ART any suspend-triggering
 * JNI call in a signal handler aborts the process (MadviseAwayAlternateSignalStack
 * CHECK), masking the original signal. Java-side reporting = CrashUtils reading
 * the persisted crash_log.md on next launch ("侦测到已发生错误").
 *
 * Java UncaughtExceptionHandler already wrote a full Java stacktrace to crash_log.md
 * BEFORE the native signal handler ran (Java Exception → logCrash → native handler
 * only supplements it). If JNI fails, crash_log.md stays on disk so CrashUtils
 * will show "侦测到已发生错误" on next app launch.
 *
 * All code in the signal handler must be async-signal-safe. We use only:
 *   open, write, close, read, fstat, time, gmtime_r, strftime, snprintf, vsnprintf,
 *   raise, sigaction, memset, strlen, memmove, strchr.
 *
 */

#include <errno.h>
#include <fcntl.h>
#include <jni.h>
#include <signal.h>
#include <stdarg.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <sys/types.h>
#include <time.h>
#include <unistd.h>

/* JavaVM pointer saved in JNI_OnLoad for later AttachCurrentThread */
static JavaVM *g_vm = NULL;

/* crash_log.md path, delivered from Java (TermuxConstants) at setup time —
 * package name varies per build variant, hardcoding it here silently broke
 * the file write (open() ENOENT) and lost all crash info. */
static char g_crash_log_path[256] = {0};

/* Saved original signal dispositions (kept for reference only) */
static struct sigaction g_old_segv;
static struct sigaction g_old_abrt;
static struct sigaction g_old_bus;
static struct sigaction g_old_fpe;
static struct sigaction g_old_ill;

/* --- async-signal-safe helpers --- */

static void write_all(int fd, const char *buf, size_t len)
{
    while (len > 0) {
        ssize_t n = write(fd, buf, len);
        if (n < 0) {
            if (errno == EINTR) continue;
            return;
        }
        buf += n;
        len -= (size_t)n;
    }
}

static void write_str(int fd, const char *s)
{
    if (s) write_all(fd, s, strlen(s));
}

static void write_timestamp(int fd)
{
    time_t now = time(NULL);
    struct tm tm;
    gmtime_r(&now, &tm);
    char tbuf[64];
    strftime(tbuf, sizeof(tbuf), "%Y-%m-%d %H:%M:%S UTC", &tm);
    write_str(fd, tbuf);
}

static const char *signal_name(int sig)
{
    switch (sig) {
        case SIGSEGV: return "SIGSEGV";
        case SIGABRT: return "SIGABRT";
        case SIGBUS:  return "SIGBUS";
        case SIGFPE:  return "SIGFPE";
        case SIGILL:  return "SIGILL";
        default:      return "UNKNOWN";
    }
}

/* Write crash info to crash_log.md. Async-signal-safe. */
static void write_crash_log(int sig, siginfo_t *si)
{
    int already_written = 0;
    struct stat st;
    if (stat(g_crash_log_path, &st) == 0 && st.st_size > 0) {
        already_written = 1;
    }

    int flags = already_written ? (O_WRONLY | O_APPEND)
                                : (O_WRONLY | O_CREAT | O_TRUNC);
    int fd = open(g_crash_log_path, flags, 0644);
    if (fd < 0) return;

    if (already_written) {
        /* Java exception already wrote its report — add visual separator + native info */
        write_str(fd, "\n\n---\n\n## Native Signal\n\n");
        write_str(fd, "**Signal**: `");
        write_str(fd, signal_name(sig));
        write_str(fd, "`\n\n");
    } else {
        /* crash_log.md is empty — this is a native crash with no Java exception before it */
        write_str(fd, "## Native Crash\n\n");
        write_str(fd, "**Signal**: `");
        write_str(fd, signal_name(sig));
        write_str(fd, "`\n\n");
    }

    write_str(fd, "**Timestamp**: `");
    write_timestamp(fd);
    write_str(fd, "`\n\n");

    /* Hardware fault address for SIGSEGV/SIGBUS/SIGILL/SIGFPE */
    if (si && (sig == SIGSEGV || sig == SIGBUS || sig == SIGILL || sig == SIGFPE)) {
        write_str(fd, "**Fault Address**: `0x");
        char hexbuf[32];
        int hlen = snprintf(hexbuf, sizeof(hexbuf), "%016lx",
                            (unsigned long)(uintptr_t)si->si_addr);
        if (hlen > 0) write_all(fd, hexbuf, (size_t)hlen);
        write_str(fd, "`\n\n");
    }

    /* Dump first 30 lines of /proc/self/maps for module context */
    int mfd = open("/proc/self/maps", O_RDONLY);
    if (mfd >= 0) {
        write_str(fd, "### Process Maps (first 30 lines)\n\n");
        char chunk[2048];
        char line_buf[512];
        int line_count = 0;
        int buf_pos = 0;

        while (line_count < 30) {
            ssize_t n = read(mfd, chunk, sizeof(chunk));
            if (n <= 0) break;

            for (ssize_t i = 0; i < n && line_count < 30; i++) {
                char c = chunk[i];
                if (c == '\n') {
                    line_buf[buf_pos] = '\0';
                    write_str(fd, "- ");
                    write_str(fd, line_buf);
                    write_str(fd, "\n");
                    line_count++;
                    buf_pos = 0;
                } else if (buf_pos < (int)sizeof(line_buf) - 1) {
                    line_buf[buf_pos++] = c;
                }
            }
        }
        close(mfd);
    }

    close(fd);
}

/* The actual signal handler. Stack may already be smashed — keep it tight. */
static void native_crash_handler(int sig, siginfo_t *si, void *ctx)
{
    (void)ctx;

    /* Step 1: Write crash_log.md FIRST — async-signal-safe persistence guarantee. */
    write_crash_log(sig, si);

    /* Step 2: Restore default handler and re-raise so system tombstone is generated.
     * NO JNI here: on Android 16 ART, any suspend-triggering JNI call inside a
     * signal handler aborts the process (MadviseAwayAlternateSignalStack CHECK),
     * turning an already-fatal signal into an unattributable runtime abort.
     * crash_log.md on disk + CrashUtils dialog on next launch is the only
     * in-process reporting path; the dialog bridge lives in Java crash handling. */
    struct sigaction sa;
    memset(&sa, 0, sizeof(sa));
    sa.sa_handler = SIG_DFL;
    sigemptyset(&sa.sa_mask);
    sigaction(sig, &sa, NULL);
    raise(sig);
}

/* --- JNI entry points --- */

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved)
{
    (void)reserved;
    g_vm = vm;
    return JNI_VERSION_1_6;
}

JNIEXPORT void JNICALL Java_com_termux_terminal_JNI_nativeSetupCrashHandler(
        JNIEnv *env, jclass clazz, jstring crashLogPath)
{
    (void)clazz;

    static int s_registered = 0;
    if (!s_registered) {
        const char *path = crashLogPath ? (*env)->GetStringUTFChars(env, crashLogPath, NULL) : NULL;
        if (path) {
            snprintf(g_crash_log_path, sizeof(g_crash_log_path), "%s", path);
            (*env)->ReleaseStringUTFChars(env, crashLogPath, path);
        }
    }
    if (s_registered) return;
    s_registered = 1;

    struct sigaction sa;
    memset(&sa, 0, sizeof(sa));
    sa.sa_sigaction = native_crash_handler;
    sa.sa_flags = SA_SIGINFO | SA_RESETHAND | SA_NODEFER;
    sigemptyset(&sa.sa_mask);

    sigaction(SIGSEGV, &sa, &g_old_segv);
    sigaction(SIGABRT, &sa, &g_old_abrt);
    sigaction(SIGBUS,  &sa, &g_old_bus);
    sigaction(SIGFPE,  &sa, &g_old_fpe);
    sigaction(SIGILL,  &sa, &g_old_ill);
}
