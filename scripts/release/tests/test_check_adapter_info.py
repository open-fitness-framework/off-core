"""Tests of scripts/release/check-adapter-info (PROJ-14 AC-4, PROJ-17 AC-7). Standard library only.

    python3 -m unittest discover -s scripts/release/tests -t scripts/release/tests

Each test copies the script into a fake repository in a temporary folder and puts a small fake
adapter JAR where the build leaves the runnable adapter JAR, so the real working tree never changes.
"""

from __future__ import annotations

import os
import shutil
import subprocess
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

SCRIPT = Path(__file__).resolve().parents[1] / "check-adapter-info"
VERSION = "0.1.1"

# Behaves like "off-conformance-adapter info --out <file>"; FAKE_INFO chooses a deviation.
FAKE_ADAPTER = """
import java.nio.file.*;
public class Main {
  public static void main(String[] args) throws Exception {
    String mode = System.getenv().getOrDefault("FAKE_INFO", "ok");
    if (!args[0].equals("info") || !args[1].equals("--out")) { System.err.println("usage"); System.exit(64); }
    Path out = Path.of(args[2]);
    switch (mode) {
      case "fail": System.err.println("info failed"); System.exit(2);
      case "stdout": System.out.println("{\\"version\\":\\"VERSION\\"}"); Files.writeString(out, "{\\"version\\":\\"VERSION\\"}"); return;
      case "garbage": Files.writeString(out, "not json"); return;
      case "array": Files.writeString(out, "[\\"VERSION\\"]"); return;
      case "nothing": return;
      default:
        String version = mode.equals("ok") ? "VERSION" : mode;
        Files.writeString(out, "{\\"version\\":\\"" + version + "\\",\\"implementation\\":\\"off-core\\"}");
    }
  }
}
""".replace("VERSION", VERSION)


@unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "needs a JDK")
class CheckAdapterInfoTest(unittest.TestCase):
    classes: Path
    _work: tempfile.TemporaryDirectory[str]

    @classmethod
    def setUpClass(cls) -> None:
        cls._work = tempfile.TemporaryDirectory(prefix="adapter-info-test-")
        cls.classes = Path(cls._work.name)
        (cls.classes / "Main.java").write_text(FAKE_ADAPTER, encoding="utf-8")
        subprocess.run(
            ["javac", "--release", "11", "-d", str(cls.classes), str(cls.classes / "Main.java")], check=True
        )

    @classmethod
    def tearDownClass(cls) -> None:
        cls._work.cleanup()

    def setUp(self) -> None:
        work = tempfile.TemporaryDirectory(prefix="adapter-info-repo-")
        self.addCleanup(work.cleanup)
        self.root = Path(work.name)
        scripts = self.root / "scripts" / "release"
        scripts.mkdir(parents=True)
        shutil.copy2(SCRIPT, scripts / "check-adapter-info")
        self.jar = self.root / "off-conformance-adapter" / "target" / f"off-conformance-adapter-{VERSION}-all.jar"
        self.jar.parent.mkdir(parents=True)
        with zipfile.ZipFile(self.jar, "w") as jar:
            jar.writestr("META-INF/MANIFEST.MF", f"Manifest-Version: 1.0\nMain-Class: Main\nImplementation-Version: {VERSION}\n")
            jar.write(self.classes / "Main.class", "Main.class")

    def run_check(self, mode: str = "ok", *args: str, actions: bool = False) -> subprocess.CompletedProcess[str]:
        env = {k: v for k, v in os.environ.items() if k not in ("GITHUB_ACTIONS", "FAKE_INFO")}
        env["FAKE_INFO"] = mode
        if actions:
            env["GITHUB_ACTIONS"] = "true"
        # From another folder: the script finds the JAR relative to the repository it lies in
        return subprocess.run(
            [sys.executable, str(self.root / "scripts" / "release" / "check-adapter-info"), *(args or (VERSION,))],
            cwd=tempfile.gettempdir(),
            env=env,
            capture_output=True,
            text=True,
        )

    def assert_fails(self, result: subprocess.CompletedProcess[str], message: str) -> None:
        self.assertEqual(result.returncode, 1, result.stderr)
        self.assertIn(message, result.stderr)
        self.assertEqual(result.stdout, "")

    def test_info_with_the_release_version_passes(self) -> None:
        result = self.run_check("ok")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn(f"info reports version {VERSION}", result.stderr)
        self.assertEqual(result.stdout, "")

    def test_rehearsal_version(self) -> None:
        self.jar.rename(self.jar.with_name("off-conformance-adapter-0.1.1-rc.1-all.jar"))
        result = self.run_check("0.1.1-rc.1", "0.1.1-rc.1")
        self.assertEqual(result.returncode, 0, result.stderr)

    def test_info_failure_fails(self) -> None:
        self.assert_fails(self.run_check("fail"), "'info --out' exited 2: info failed")

    def test_other_version_fails(self) -> None:
        self.assert_fails(self.run_check("0.0.9"), f"'info' reports version '0.0.9', expected {VERSION}")

    def test_output_on_stdout_fails(self) -> None:
        self.assert_fails(self.run_check("stdout"), "'info' wrote to stdout")

    def test_no_json_result_fails(self) -> None:
        self.assert_fails(self.run_check("garbage"), "'info' did not write a JSON result")
        self.assert_fails(self.run_check("nothing"), "'info' did not write a JSON result")
        self.assert_fails(self.run_check("array"), "'info' reports version None")

    def test_missing_jar_fails(self) -> None:
        self.jar.unlink()
        self.assert_fails(
            self.run_check("ok"), f"off-conformance-adapter/target/off-conformance-adapter-{VERSION}-all.jar: missing"
        )

    def test_missing_or_empty_version_is_a_usage_error(self) -> None:
        for args in ([], [" "]):
            result = subprocess.run(
                [sys.executable, str(self.root / "scripts" / "release" / "check-adapter-info"), *args],
                capture_output=True,
                text=True,
            )
            self.assertEqual(result.returncode, 2, args)
            self.assertEqual(result.stdout, "")

    def test_in_github_actions_annotations_go_to_stderr_and_stdout_stays_empty(self) -> None:
        passed = self.run_check("ok", actions=True)
        self.assertEqual(passed.returncode, 0, passed.stderr)
        self.assertEqual(passed.stdout, "")
        failed = self.run_check("0.0.9", actions=True)
        self.assertEqual(failed.returncode, 1)
        self.assertEqual(failed.stdout, "")
        self.assertIn("::error::off-conformance-adapter/target/", failed.stderr)


if __name__ == "__main__":
    unittest.main()
