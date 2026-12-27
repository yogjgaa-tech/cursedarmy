package com.cursedarmy.util

import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

object ShellUtil {
    data class Result(val exitCode: Int, val stdout: String, val stderr: String)

    fun run(builder: ProcessBuilder, onLine: ((String) -> Unit)? = null): Result {
        val process = builder.start()
        val stdout = StringBuilder()
        val stderr = StringBuilder()
        val outThread = Thread {
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                reader.lineSequence().forEach { line -> stdout.appendLine(line); onLine?.invoke(line) }
            }
        }.apply { isDaemon = true; start() }
        val errThread = Thread {
            BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                reader.lineSequence().forEach { line -> stderr.appendLine(line); onLine?.invoke("[stderr] $line") }
            }
        }.apply { isDaemon = true; start() }
        val exit = process.waitFor()
        outThread.join()
        errThread.join()
        return Result(exit, stdout.toString(), stderr.toString())
    }

    fun run(command: List<String>, onLine: ((String) -> Unit)? = null): Result =
        run(ProcessBuilder(command), onLine)
}
