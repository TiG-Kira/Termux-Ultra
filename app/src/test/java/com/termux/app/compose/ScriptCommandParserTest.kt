package com.termux.app.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 脚本执行命令解析单测：覆盖 `~/test.sh`、`$HOME`、source/dot、前缀执行器与误判防护。
 */
class ScriptCommandParserTest {

    @Test
    fun directHomeAndPathScripts() {
        assertEquals("~/test.sh", ScriptCommandParser.extractScriptPath("~/test.sh"))
        assertEquals("~/test.sh", ScriptCommandParser.extractScriptPath("~/test.sh arg1 arg2"))
        assertEquals("./test.sh", ScriptCommandParser.extractScriptPath("./test.sh"))
        assertEquals("/opt/scripts/run.sh", ScriptCommandParser.extractScriptPath("/opt/scripts/run.sh"))
        assertEquals("scripts/run", ScriptCommandParser.extractScriptPath("scripts/run --flag"))
        assertEquals("~/test", ScriptCommandParser.extractScriptPath("~/test"))
        assertEquals("test.sh", ScriptCommandParser.extractScriptPath("test.sh"))
        assertEquals("/tmp/my script.sh", ScriptCommandParser.extractScriptPath("\"/tmp/my script.sh\" arg"))

        assertFalse(ScriptCommandParser.extractInvocation("~/test.sh")!!.explicitScriptRunner)
        assertFalse(ScriptCommandParser.extractInvocation("./test.sh")!!.explicitScriptRunner)
    }

    @Test
    fun interpreterAndSourceInvocations() {
        val bash = ScriptCommandParser.extractInvocation("bash ~/test.sh")!!
        assertEquals("~/test.sh", bash.path)
        assertTrue(bash.explicitScriptRunner)

        val bashOpt = ScriptCommandParser.extractInvocation("bash -x ~/test.sh")!!
        assertEquals("~/test.sh", bashOpt.path)
        assertTrue(bashOpt.explicitScriptRunner)

        val sh = ScriptCommandParser.extractInvocation("sh test.sh")!!
        assertEquals("test.sh", sh.path)
        assertTrue(sh.explicitScriptRunner)

        val source = ScriptCommandParser.extractInvocation("source ~/.bashrc")!!
        assertEquals("~/.bashrc", source.path)
        assertTrue(source.explicitScriptRunner)

        val dot = ScriptCommandParser.extractInvocation(". ./env.sh")!!
        assertEquals("./env.sh", dot.path)
        assertTrue(dot.explicitScriptRunner)

        val zsh = ScriptCommandParser.extractInvocation("zsh scripts/deploy")!!
        assertEquals("scripts/deploy", zsh.path)
        assertTrue(zsh.explicitScriptRunner)
    }

    @Test
    fun inlineCommandModeIsNotScriptFile() {
        assertNull(ScriptCommandParser.extractInvocation("bash -c 'echo hi'"))
        assertNull(ScriptCommandParser.extractInvocation("sh -lc 'cd ~ && ./run.sh'"))
        assertNull(ScriptCommandParser.extractInvocation("bash"))
        assertNull(ScriptCommandParser.extractInvocation("sh -x"))
    }

    @Test
    fun prefixesAndEnvironmentAssignments() {
        assertEquals("~/test.sh", ScriptCommandParser.extractScriptPath("FOO=1 ~/test.sh"))
        assertEquals("~/test.sh", ScriptCommandParser.extractScriptPath("FOO=1 BAR=2 ~/test.sh a b"))
        assertEquals("~/test.sh", ScriptCommandParser.extractScriptPath("env FOO=1 ~/test.sh"))
        assertEquals("~/test.sh", ScriptCommandParser.extractScriptPath("env FOO=1 bash ~/test.sh"))
        assertEquals("~/test.sh", ScriptCommandParser.extractScriptPath("nohup ~/test.sh"))
        assertEquals("~/test.sh", ScriptCommandParser.extractScriptPath("timeout 10s ~/test.sh"))
        assertEquals("~/test.sh", ScriptCommandParser.extractScriptPath("nice -n 5 ~/test.sh"))
        assertEquals("~/test.sh", ScriptCommandParser.extractScriptPath("sudo -u root ~/test.sh"))
        assertEquals("~/test.sh", ScriptCommandParser.extractScriptPath("command ~/test.sh"))
        assertEquals("~/test.sh", ScriptCommandParser.extractScriptPath("env bash ~/test.sh"))

        // 仅赋值不执行命令
        assertNull(ScriptCommandParser.extractScriptPath("VAR=~/test.sh"))
        assertNull(ScriptCommandParser.extractScriptPath("FOO=1"))
    }

    @Test
    fun regularCommandsWithScriptArgumentsAreNotScriptExecution() {
        assertNull(ScriptCommandParser.extractScriptPath("cat ~/test.sh"))
        assertNull(ScriptCommandParser.extractScriptPath("vim test.sh"))
        assertNull(ScriptCommandParser.extractScriptPath("nano ./test.sh"))
        assertNull(ScriptCommandParser.extractScriptPath("git diff test.sh"))
        assertNull(ScriptCommandParser.extractScriptPath("echo ~/test.sh"))
        assertNull(ScriptCommandParser.extractScriptPath("grep -n foo /tmp/test.sh"))
        assertNull(ScriptCommandParser.extractScriptPath("ls -la /data/data/com.termux/files/home"))
        assertNull(ScriptCommandParser.extractScriptPath("rm -rf /tmp/foo.sh"))
        assertNull(ScriptCommandParser.extractScriptPath("cd ~"))
        assertNull(ScriptCommandParser.extractScriptPath(""))
        assertNull(ScriptCommandParser.extractScriptPath(null))
    }

    @Test
    fun pathExpansion() {
        val home = "/data/data/com.termux/files/home"
        val cwd = "/data/data/com.termux/files/home/proj"
        assertEquals("$home/test.sh", ScriptCommandParser.expandPath("~/test.sh", home, cwd))
        assertEquals(home, ScriptCommandParser.expandPath("~", home, cwd))
        assertEquals("$home/test.sh", ScriptCommandParser.expandPath("\$HOME/test.sh", home, cwd))
        assertEquals("$home/test.sh", ScriptCommandParser.expandPath("\${HOME}/test.sh", home, cwd))
        assertEquals("$cwd/test.sh", ScriptCommandParser.expandPath("\$PWD/test.sh", home, cwd))
        assertEquals("$cwd/test.sh", ScriptCommandParser.expandPath("\${PWD}/test.sh", home, cwd))
        assertEquals("./test.sh", ScriptCommandParser.expandPath("./test.sh", home, cwd))
        assertEquals("/tmp/my script.sh", ScriptCommandParser.expandPath("\"/tmp/my script.sh\"", home, cwd))
    }

    @Test
    fun candidateResolutionOrder() {
        val home = "/data/home"
        val cwd = "/data/home/proj"
        val pathEnv = "/usr/bin:$home/bin"

        assertEquals(
            listOf("/data/home/proj/run.sh"),
            ScriptCommandParser.candidatePaths("/data/home/proj/run.sh", home, cwd, pathEnv)
        )
        assertEquals(
            listOf("/data/home/test.sh"),
            ScriptCommandParser.candidatePaths("~/test.sh", home, cwd, pathEnv)
        )

        val rel = ScriptCommandParser.candidatePaths("./run.sh", home, cwd, pathEnv)
        assertTrue(rel.first().startsWith(cwd))
        assertTrue(rel.any { it.startsWith(home) })

        val bare = ScriptCommandParser.candidatePaths("test.sh", home, cwd, pathEnv)
        assertTrue(bare.any { it.startsWith(cwd) })
        assertTrue(bare.any { it == "/usr/bin/test.sh" })
        assertTrue(bare.any { it == "$home/bin/test.sh" })
    }

    @Test
    fun shellSuffixDetection() {
        assertTrue(ScriptCommandParser.looksLikeShellScriptSuffix("test.sh"))
        assertTrue(ScriptCommandParser.looksLikeShellScriptSuffix("/tmp/FOO.BASH"))
        assertFalse(ScriptCommandParser.looksLikeShellScriptSuffix("gradlew"))
        assertFalse(ScriptCommandParser.looksLikeShellScriptSuffix("main.kt"))
    }
}
