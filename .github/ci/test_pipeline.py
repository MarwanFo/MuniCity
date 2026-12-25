import os
import subprocess
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import pipeline


class PipelineTest(unittest.TestCase):
    def setUp(self):
        work = tempfile.TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.addCleanup(os.chdir, Path.cwd())
        os.chdir(work.name)
        self.application(".")

    def application(self, name):
        folder = Path(name)
        folder.mkdir(parents=True, exist_ok=True)
        (folder / "pom.xml").touch()
        (folder / "Dockerfile").touch()

    def test_core_and_future_modules(self):
        self.assertEqual({"municity-core": Path(".")}, pipeline.modules())
        self.application("gateway")
        self.application("services/tax-service")
        self.application("services/notification-service")
        self.assertEqual({
            "municity-core": Path("."),
            "municity-gateway": Path("gateway"),
            "municity-tax-service": Path("services/tax-service"),
            "municity-notification-service": Path("services/notification-service"),
        }, pipeline.modules())

    def test_missing_dockerfile_and_duplicate_name(self):
        self.application("gateway")
        Path("gateway/Dockerfile").unlink()
        with self.assertRaisesRegex(ValueError, "Dockerfile"):
            pipeline.modules()
        self.application("gateway")
        self.application("services/gateway")
        with self.assertRaisesRegex(ValueError, "double"):
            pipeline.modules()

    @patch("pipeline.subprocess.run")
    def test_verify_each_module_and_generate_sonar_paths(self, run):
        self.application("services/tax-service")
        apps = pipeline.modules()
        for folder in apps.values():
            for name in ("src/main", "src/test", "target/classes", "target/failsafe-reports"):
                (folder / name).mkdir(parents=True)
            (folder / "target/failsafe-reports/TEST-AppIT.xml").write_text('<testsuite tests="1"/>')
        report = Path("target/site/jacoco/jacoco.xml")
        report.parent.mkdir(parents=True)
        report.write_text('<report><counter type="LINE" covered="3" missed="2"/></report>')
        pipeline.verify(apps)
        self.assertEqual([call.kwargs["cwd"] for call in run.call_args_list], list(apps.values()))
        sonar = (pipeline.OUT / "sonar.properties").read_text()
        self.assertIn("sonar.sources=src/main,services/tax-service/src/main", sonar)
        self.assertIn("sonar.java.binaries=target/classes,services/tax-service/target/classes", sonar)

    def test_coverage_boundary(self):
        report = Path("jacoco.xml")
        for covered in (0, 59, 60, 100):
            report.write_text(f'<report><counter type="LINE" missed="{100-covered}" '
                              f'covered="{covered}"/></report>')
            if covered < 60:
                with self.assertRaises(ValueError):
                    pipeline.check_coverage(report)
            else:
                pipeline.check_coverage(report)

    def test_notification_requires_live_smtp_scenario(self):
        folder = Path("services/notification-service")
        report = folder / "target/surefire-reports/TEST-ma.municity.notification.EmailDispatchTest.xml"
        report.parent.mkdir(parents=True)
        for result in ("<skipped/>", "<failure/>", "<error/>", ""):
            report.write_text('<testsuite><testcase name="unit"/>'
                              '<testcase name="smtpEmailSenderSpeaksValidSmtpToLocalServer">'
                              f'{result}</testcase></testsuite>')
            if result:
                with self.assertRaises(ValueError):
                    pipeline.check_integration(folder)
            else:
                pipeline.check_integration(folder)

    def test_missing_or_skipped_integration_tests(self):
        folder = Path(".")
        with self.assertRaises(ValueError):
            pipeline.check_integration(folder)
        report = folder / "target/failsafe-reports/TEST-ExampleIT.xml"
        report.parent.mkdir(parents=True)
        report.write_text('<testsuite tests="1" skipped="1"/>')
        with self.assertRaises(ValueError):
            pipeline.check_integration(folder)
        report.write_text('<testsuite tests="1" skipped="0"/>')
        pipeline.check_integration(folder)

    @patch("pipeline.subprocess.run")
    def test_dependency_reports_require_both_formats(self, run):
        run.return_value = subprocess.CompletedProcess([], 0)
        folder = Path("target")
        folder.mkdir()
        html = folder / "dependency-check-report.html"
        json = folder / "dependency-check-report.json"
        html.write_text("<html/>")
        json.write_text("{}")
        pipeline.dependencies(pipeline.modules())
        self.assertIn("-Dformats=HTML,JSON", run.call_args.args[0])
        for report in (html, json):
            with self.subTest(missing=report.name):
                report.unlink()
                with self.assertRaises(SystemExit):
                    pipeline.dependencies(pipeline.modules())
                report.touch()

    @patch("pipeline.subprocess.run")
    def test_dependency_failure_is_blocking(self, run):
        report = Path("target/dependency-check-report.json")
        report.parent.mkdir()
        report.write_text("{}")
        report.with_suffix(".html").write_text("<html/>")
        run.return_value = subprocess.CompletedProcess([], 1)
        with self.assertRaises(SystemExit):
            pipeline.dependencies(pipeline.modules())
        self.assertIn("-DfailBuildOnCVSS=9", run.call_args.args[0])

    @patch("pipeline.subprocess.check_output", return_value="1000:1000")
    @patch("pipeline.subprocess.run")
    def test_scanner_failure_is_blocking(self, run, inspect):
        run.side_effect = [None, None, subprocess.CalledProcessError(1, "trivy")]
        with self.assertRaises(SystemExit):
            pipeline.images(pipeline.modules())
        command = run.call_args.args[0]
        self.assertEqual("CRITICAL", command[command.index("--severity") + 1])
        self.assertEqual("1", command[command.index("--exit-code") + 1])
        self.assertEqual("/images/municity-core.tar", command[command.index("--input") + 1])
