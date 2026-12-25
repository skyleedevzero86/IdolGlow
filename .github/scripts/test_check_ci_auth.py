import os
import sys
import tempfile
import unittest
from collections import defaultdict

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import check_ci_auth as checker

SOURCE = """package sample

class AccessTest {
    @Test
    fun rejectsAnonymous() {
        val body = "{\\"a\\": \\"${value("}")}\\"}"
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["a", "b", "c"])
    fun rejectsPath(path: String) {}
}

class ComputedTest {
    @ParameterizedTest
    @MethodSource("cases")
    fun rejectsCase(value: Int) {}

    companion object {
        @JvmStatic
        fun cases() = (1..3).map { it }
    }
}
"""
ACCESS = "sample.AccessTest"
COMPUTED = "sample.ComputedTest"
ANONYMOUS = ("rejectsAnonymous()", "success", "rejectsAnonymous()")
XML_MARKS = {"success": "", "failures": "<failure/>", "skipped": "<skipped/>"}


def invocations(method, statuses):
    return [(f"[{n}] {method}", status, f"{method}(String)[{n}]") for n, status in enumerate(statuses, 1)]


def write(root, name, text):
    path = os.path.join(root, name)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as handle:
        handle.write(text)


def page(crumbs, rows):
    body = "".join(f'<tr><td class="{s}">{n}</td><td class="path">{p}</td></tr>' for s, n, p in rows)
    table = f'<h2>All</h2><table class="test-results">{body}</table>'
    return f'<div class="breadcrumbs">{" &gt; ".join(["all", *crumbs])}</div>{table}'


def write_html(root, number, owner, cases):
    rows, groups = [], defaultdict(list)
    for name, status, path in cases:
        method, bracket, _ = path.partition("[")
        if bracket:
            groups[method].append((status, name, path))
        else:
            rows.append((status, name, path))
    for index, (method, group) in enumerate(groups.items()):
        rows.append((group[0][0], f'<a href="m{index}/index.html">{method}</a>', method))
        write(root, f"reports/tests/test/c{number}/m{index}/index.html", page([owner, method], group))
    write(root, f"reports/tests/test/c{number}/index.html", page([owner], rows))


def write_report(root, results, shown):
    for owner, cases in results.items():
        body = "".join(f'<testcase name="{n}" classname="{owner}">{XML_MARKS[s]}</testcase>' for n, s, _ in cases)
        write(root, f"test-results/test/TEST-{owner}.xml", f"<testsuite>{body}</testsuite>")
    for number, (owner, cases) in enumerate(shown.items()):
        write_html(root, number, owner, cases)


def judge(lines, results, shown=None):
    with tempfile.TemporaryDirectory() as repo:
        write(repo, "backend/src/test/kotlin/sample/AccessTest.kt", SOURCE)
        write(repo, "list.txt", "\n".join(lines))
        build = os.path.join(repo, "build")
        write_report(build, results, shown or results)
        _, verdicts, problems = checker.check(build, [os.path.join(repo, "list.txt")], repo)
    return {v.method: v.status for v in verdicts}, problems, checker.passed(verdicts, problems)


class CheckCiAuthTest(unittest.TestCase):
    def test_every_invocation_passing_is_a_pass(self):
        # given
        results = {ACCESS: [ANONYMOUS, *invocations("rejectsPath", ["success"] * 3)]}

        # when
        statuses, problems, passed = judge(["AccessTest"], results)

        # then
        self.assertEqual({"rejectsAnonymous": checker.PASS, "rejectsPath": checker.PASS}, statuses)
        self.assertEqual([], problems)
        self.assertTrue(passed)

    def test_one_passing_invocation_does_not_pass_the_method(self):
        # given
        results = {ACCESS: invocations("rejectsPath", ["success"])}

        # when
        statuses, _, passed = judge(["AccessTest#rejectsPath"], results)

        # then
        self.assertEqual({"rejectsPath": checker.PARTIAL}, statuses)
        self.assertFalse(passed)

    def test_method_without_any_result_is_not_run(self):
        # given
        results = {ACCESS: [ANONYMOUS]}

        # when
        statuses, _, passed = judge(["AccessTest"], results)

        # then
        self.assertEqual({"rejectsAnonymous": checker.PASS, "rejectsPath": checker.NOT_RUN}, statuses)
        self.assertFalse(passed)

    def test_uncountable_source_is_unknown_even_when_all_results_pass(self):
        # given
        results = {COMPUTED: invocations("rejectsCase", ["success"] * 3)}

        # when
        statuses, _, passed = judge(["ComputedTest"], results)

        # then
        self.assertEqual({"rejectsCase": checker.UNKNOWN}, statuses)
        self.assertFalse(passed)

    def test_result_that_matches_no_method_blocks_the_pass(self):
        # given
        results = {ACCESS: [ANONYMOUS, ("renamed()", "success", "renamed()")]}

        # when
        _, problems, passed = judge(["AccessTest#rejectsAnonymous"], results)

        # then
        self.assertEqual(1, len(problems))
        self.assertFalse(passed)

    def test_html_that_differs_from_xml_is_unknown(self):
        # given
        results = {ACCESS: [ANONYMOUS, *invocations("rejectsPath", ["success"] * 3)]}
        shown = {ACCESS: [ANONYMOUS]}

        # when
        statuses, _, passed = judge(["AccessTest"], results, shown)

        # then
        self.assertEqual({"rejectsAnonymous": checker.UNKNOWN, "rejectsPath": checker.UNKNOWN}, statuses)
        self.assertFalse(passed)

    def test_failed_and_skipped_results_are_reported_as_such(self):
        # given
        skipped = ("rejectsAnonymous()", "skipped", "rejectsAnonymous()")
        results = {ACCESS: [skipped, *invocations("rejectsPath", ["success", "failures", "success"])]}

        # when
        statuses, _, passed = judge(["AccessTest"], results)

        # then
        self.assertEqual({"rejectsAnonymous": checker.SKIP, "rejectsPath": checker.FAIL}, statuses)
        self.assertFalse(passed)

    def test_listed_name_missing_from_source_blocks_the_pass(self):
        # given
        results = {ACCESS: [ANONYMOUS]}

        # when
        _, problems, passed = judge(["AccessTest#rejectsAnonymous", "AccessTest#gone", "GoneTest"], results)

        # then
        self.assertEqual(2, len(problems))
        self.assertFalse(passed)


if __name__ == "__main__":
    unittest.main()
