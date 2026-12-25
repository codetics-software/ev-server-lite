# EV Supervision Lite — built by Kevin Vavelin, Codetics
# https://codetics.fr
# Copyright (c) 2026 Kevin Vavelin, Codetics
# SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

import json
import runpy
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path


class XcodeTests(unittest.TestCase):
    def test_counts_cases_once_and_checks_summary(self):
        convert = runpy.run_path(str(Path(__file__).with_name("xcresult-junit.py")))["convert"]
        report = {"testNodes": [{"nodeType": "Test Suite", "children": [
            {"nodeType": "Test Case", "name": "parameterized", "result": "Passed",
             "children": [{"nodeType": "Arguments", "name": "example", "result": "Passed"}]},
            {"nodeType": "Test Case", "name": "live", "result": "Skipped"},
            {"nodeType": "Test Case", "name": "failed", "result": "Failed",
             "children": [{"nodeType": "Failure Message", "name": "check <value>"}]},
        ]}]}
        summary = {"title": "App", "totalTestCount": 3, "passedTests": 1,
                   "failedTests": 1, "skippedTests": 1}
        suite = convert(report, summary).getroot()
        self.assertEqual(len(suite.findall("testcase")), 3)
        self.assertEqual(len(suite.findall("testcase/skipped")), 1)
        self.assertEqual(suite.find("testcase/failure").get("message"), "check <value>")
        with self.assertRaises(ValueError):
            convert(report, {**summary, "skippedTests": 0})


class ReportTests(unittest.TestCase):
    def setUp(self):
        scratch = tempfile.TemporaryDirectory()
        self.addCleanup(scratch.cleanup)
        self.root = Path(scratch.name)
        self.site = self.root / "site"

    def junit(self, component, xml):
        folder = self.root / f"report-{component}" / "junit"
        folder.mkdir(parents=True)
        (folder / "test.xml").write_text(xml)

    def build(self, jobs=None):
        subprocess.run(
            [sys.executable, Path(__file__).with_name("build-test-report.py"), self.root, self.site],
            check=True, capture_output=True, env={"TEST_JOB_RESULTS": json.dumps(jobs or {})},
        )
        self.page = (self.site / "reports/index.html").read_text()
        return json.loads((self.site / "badges/tests.json").read_text())

    def test_nested_suites_count_each_case_once_and_separate_skips(self):
        self.junit("server", """<testsuites><testsuite><testsuite>
            <testcase/><testcase><skipped/></testcase>
            </testsuite></testsuite></testsuites>""")
        for component in ("dashboard", "android", "ios"):
            self.junit(component, "<testsuite><testcase/></testsuite>")
        badge = self.build()
        self.assertEqual(badge["message"], "4 passed, 1 skipped")
        self.assertEqual(badge["color"], "brightgreen")

    def test_missing_and_all_skipped_suites_are_incomplete(self):
        self.junit("server", "<testsuite><testcase/></testsuite>")
        self.junit("ios", "<testsuite><testcase><skipped/></testcase></testsuite>")
        (self.root / "report-server/coverage").mkdir()
        badge = self.build()
        self.assertEqual(badge["message"], "1 passed, 1 skipped, incomplete")
        self.assertEqual(badge["color"], "orange")
        self.assertNotIn("Coverage report", self.page)
        self.assertIn('class="skipped"', self.page)

    def test_failure_and_error_take_precedence_and_escape_names(self):
        self.junit("android", """<testsuite>
            <testcase name="&lt;case&gt;"><failure/></testcase>
            <testcase><error/></testcase></testsuite>""")
        badge = self.build()
        self.assertEqual(badge["message"], "0 passed, 2 failed, incomplete")
        self.assertEqual(badge["color"], "red")
        self.assertIn("&lt;case&gt;", self.page)

    def test_corrupt_junit_cannot_silently_disappear(self):
        self.junit("dashboard", "<testsuite>")
        with self.assertRaises(subprocess.CalledProcessError):
            self.build()

    def test_browser_failure_overrides_green_unit_tests(self):
        for component in ("dashboard", "server", "android", "ios"):
            self.junit(component, "<testsuite><testcase/></testsuite>")
        badge = self.build({"browser": {"result": "failure"}})
        self.assertEqual(badge["message"], "4 passed, CI failed")
        self.assertEqual(badge["color"], "red")
        self.assertIn("Playwright browser checks · failure", self.page)
