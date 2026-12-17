package com.yznacodedev

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.json.JSONObject

data class LocalExecutionResult(
    val output: String,
    val error: String,
    val succeeded: Boolean
)

object LocalPythonRunner {
    fun execute(context: Context, source: String, stdin: String = "", filename: String = "main.py"): LocalExecutionResult {
        require(source.length <= 500_000) { "Python source exceeds the 500 KB local-runner limit." }
        require(stdin.length <= 20_000) { "Program input exceeds the 20 KB limit." }

        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(context.applicationContext))
        }

        val raw = Python.getInstance()
            .getModule("codedev_runner")
            .callAttr("run_code", source, stdin, filename, java.io.File(context.filesDir, "python-packages").absolutePath)
            .toString()
        val result = JSONObject(raw)
        return LocalExecutionResult(
            output = result.optString("output"),
            error = result.optString("error"),
            succeeded = result.optBoolean("ok", false)
        )
    }
}
