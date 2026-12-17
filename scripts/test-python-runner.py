import importlib.util
import json
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
RUNNER_PATH = ROOT / "app" / "src" / "main" / "python" / "codedev_runner.py"
SPEC = importlib.util.spec_from_file_location("codedev_runner", RUNNER_PATH)
RUNNER = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(RUNNER)


class PythonRunnerStdinTests(unittest.TestCase):
    def execute(self, source, stdin=""):
        return json.loads(RUNNER.run_code(source, stdin, "main.py"))

    def test_input_reads_supplied_line(self):
        result = self.execute('name = input()\nprint("Hello", name)', "Yazan\n")
        self.assertTrue(result["ok"])
        self.assertEqual(result["output"], "Hello Yazan\n")

    def test_multiple_input_calls_read_separate_lines(self):
        result = self.execute('a = input()\nb = input()\nprint(int(a) + int(b))', "12\n30\n")
        self.assertTrue(result["ok"])
        self.assertEqual(result["output"], "42\n")

    def test_input_prompt_is_captured(self):
        result = self.execute('name = input("Name: ")\nprint(name)', "CodeDev\n")
        self.assertTrue(result["ok"])
        self.assertEqual(result["output"], "Name: CodeDev\n")

    def test_empty_line_is_a_valid_input_value(self):
        result = self.execute('print(repr(input()))', "\n")
        self.assertTrue(result["ok"])
        self.assertEqual(result["output"], "''\n")

    def test_missing_input_raises_eof_error(self):
        result = self.execute('input()')
        self.assertFalse(result["ok"])
        self.assertIn("EOFError: EOF when reading a line", result["error"])

    def test_sys_stdin_readline_uses_supplied_input(self):
        result = self.execute('import sys\nprint(sys.stdin.readline().strip())', "stdin works\n")
        self.assertTrue(result["ok"])
        self.assertEqual(result["output"], "stdin works\n")

    def test_unicode_input_and_output(self):
        result = self.execute('print(input())', "مرحبا\n")
        self.assertTrue(result["ok"])
        self.assertEqual(result["output"], "مرحبا\n")

    def test_installed_package_directory_is_added_to_import_path(self):
        import tempfile
        with tempfile.TemporaryDirectory() as packages:
            Path(packages, "codedev_sample.py").write_text("VALUE = 42\\n", encoding="utf-8")
            result = json.loads(RUNNER.run_code("import codedev_sample\\nprint(codedev_sample.VALUE)", "", "main.py", packages))
        self.assertTrue(result["ok"])
        self.assertEqual(result["output"], "42\\n")


if __name__ == "__main__":
    unittest.main(verbosity=2)
