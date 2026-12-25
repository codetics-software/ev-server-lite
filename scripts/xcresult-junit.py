#!/usr/bin/env python3
# EV Supervision Lite — built by Kevin Vavelin, Codetics
# https://codetics.fr
# Copyright (c) 2026 Kevin Vavelin, Codetics
# SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

"""Convert one Xcode test configuration to JUnit, counting parameterized tests once."""

import json
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def walk(nodes):
    for node in nodes:
        yield node
        yield from walk(node.get("children", []))


def convert(report, summary):
    suite = ET.Element("testsuite", name=summary["title"])
    counts = {"Passed": 0, "Failed": 0, "Skipped": 0}
    for node in walk(report["testNodes"]):
        if node["nodeType"] != "Test Case":
            continue
        result = node["result"]
        counts[result] += 1
        classname = node.get("nodeIdentifier", "").rpartition("/")[0] or summary["title"]
        case = ET.SubElement(suite, "testcase", classname=classname, name=node["name"],
                             time=str(node.get("durationInSeconds", 0)))
        if result != "Passed":
            messages = [entry["name"] for entry in walk(node.get("children", []))
                        if entry["nodeType"] == "Failure Message"]
            ET.SubElement(case, "skipped" if result == "Skipped" else "failure",
                          message="\n".join(messages) or result)

    if not len(suite) or len(suite) != summary["totalTestCount"] or any(
        count != summary[result.lower() + "Tests"] for result, count in counts.items()
    ):
        raise ValueError(f"Xcode summary disagrees with exported tests: {counts}")
    suite.attrib.update(tests=str(len(suite)), errors="0", failures=str(counts["Failed"]),
                        skipped=str(counts["Skipped"]))
    return ET.ElementTree(suite)


if __name__ == "__main__":
    tests, summary, output = map(Path, sys.argv[1:])
    tree = convert(json.loads(tests.read_text()), json.loads(summary.read_text()))
    tree.write(output, encoding="utf-8", xml_declaration=True)
