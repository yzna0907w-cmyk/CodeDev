import contextlib
import io
import json
import sys
import traceback


def run_code(source, stdin_text="", filename="main.py", packages_path=""):
    if packages_path and packages_path not in sys.path:
        sys.path.insert(0, packages_path)
    output = io.StringIO()
    input_stream = io.StringIO(stdin_text)

    def read_input(prompt=""):
        if prompt:
            print(prompt, end="", file=output)
        line = input_stream.readline()
        if line == "":
            raise EOFError("EOF when reading a line")
        return line.rstrip("\r\n")

    namespace = {
        "__name__": "__main__",
        "__file__": filename,
        "input": read_input,
    }

    original_stdin = sys.stdin
    try:
        sys.stdin = input_stream
        with contextlib.redirect_stdout(output), contextlib.redirect_stderr(output):
            exec(compile(source, filename, "exec"), namespace, namespace)
        result = {
            "ok": True,
            "output": output.getvalue(),
            "error": "",
        }
    except BaseException:
        result = {
            "ok": False,
            "output": output.getvalue(),
            "error": traceback.format_exc(),
        }
    finally:
        sys.stdin = original_stdin

    return json.dumps(result, ensure_ascii=False)
