import argparse
import os
import posixpath
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile
from collections import Counter, defaultdict
from dataclasses import dataclass, field
from html.parser import HTMLParser

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))
XML_ROOT = "test-results/test/"
HTML_ROOT = "reports/tests/test/"
DEFAULT_LISTS = ("auth-classes.txt", "auth-added.txt")
PASS, FAIL, SKIP, PARTIAL, NOT_RUN, UNKNOWN = "통과", "실패", "건너뜀", "일부 실행", "미실행", "판정 불가"
STATUSES = (PASS, FAIL, SKIP, PARTIAL, NOT_RUN, UNKNOWN)
PATH = re.compile(r"^(.*)\(([^()]*)\)(?:\[(\d+)\])?$")
sys.path.insert(0, HERE)

from ci_auth_sources import (
    SOURCE_ROOTS,
    TEST_ANNOTATIONS,
    InputError,
    Sources,
    all_methods,
    invocation_count,
    read_sources,
)


class Report:
    def __init__(self, path):
        self.root, self.zip = path, None
        if os.path.isdir(path):
            walked = os.walk(path)
            self.names = {os.path.relpath(os.path.join(d, n), path).replace(os.sep, "/") for d, _, ns in walked for n in ns}
        elif zipfile.is_zipfile(path):
            self.zip = zipfile.ZipFile(path)
            self.names = set(self.zip.namelist())
        else:
            raise InputError(f"보고서를 읽을 수 없습니다: {path}")

    def read(self, name):
        if self.zip:
            return self.zip.read(name)
        with open(os.path.join(self.root, name), "rb") as handle:
            return handle.read()


class Page(HTMLParser):
    def __init__(self, text):
        super().__init__()
        self.crumb_text, self.heading, self.tables = "", "", []
        self.in_crumbs = self.in_heading = False
        self.table = self.row = self.cell = None
        self.feed(text)
        self.crumbs = [part.strip() for part in self.crumb_text.split(">") if part.strip()]

    def handle_starttag(self, tag, attrs):
        values = dict(attrs)
        if tag == "div" and values.get("class") == "breadcrumbs":
            self.in_crumbs = True
        elif tag == "h2":
            self.in_heading, self.heading = True, ""
        elif tag == "table" and values.get("class") == "test-results":
            self.table = []
            self.tables.append((self.heading.strip(), self.table))
        elif tag == "tr" and self.table is not None:
            self.row = []
        elif tag == "td" and self.row is not None:
            self.cell = {"class": values.get("class") or "", "text": "", "href": None}
        elif tag == "a" and self.cell is not None:
            self.cell["href"] = values.get("href")

    def handle_endtag(self, tag):
        if tag == "div":
            self.in_crumbs = False
        elif tag == "h2":
            self.in_heading = False
        elif tag == "td" and self.cell is not None:
            self.row.append(self.cell)
            self.cell = None
        elif tag == "tr" and self.row is not None:
            if len(self.row) > 1 and self.row[1]["class"] == "path":
                self.table.append(self.row)
            self.row = None
        elif tag == "table":
            self.table = None

    def handle_data(self, data):
        if self.in_crumbs:
            self.crumb_text += data
        elif self.in_heading:
            self.heading += data
        elif self.cell is not None:
            self.cell["text"] += data


def leaves(pages, name):
    tables = pages[name].tables
    table = dict(tables).get("All") or (tables[0][1] if tables else [])
    found = []
    for first, path, *_ in table:
        target = posixpath.normpath(posixpath.join(posixpath.dirname(name), first["href"] or ""))
        if first["href"] and first["href"].endswith("index.html") and target in pages:
            found += leaves(pages, target)
        else:
            found.append((first["text"].strip(), first["class"], path["text"].strip()))
    return found


def html_results(report):
    names = [n for n in report.names if n.startswith(HTML_ROOT) and n.endswith("index.html")]
    pages = {name: Page(report.read(name).decode("utf-8")) for name in names}
    return {p.crumbs[1]: leaves(pages, n) for n, p in pages.items() if len(p.crumbs) == 2 and p.crumbs[0] == "all"}


def xml_results(report):
    results = defaultdict(list)
    for name in sorted(report.names):
        if not (name.startswith(XML_ROOT) and name.endswith(".xml")):
            continue
        for case in ET.fromstring(report.read(name)).iter("testcase"):
            failed = case.find("failure") is not None or case.find("error") is not None
            status = "failures" if failed else "skipped" if case.find("skipped") is not None else "success"
            results[case.get("classname")].append((case.get("name").strip(), status))
    return results


@dataclass
class Verdict:
    owner: str
    method: str
    status: str
    note: str = ""
    results: list = field(default_factory=list)


def judge_method(method, results, sources):
    statuses = {status for status, _ in results}
    if not results:
        return NOT_RUN, ""
    if "failures" in statuses:
        return FAIL, ""
    if "skipped" in statuses:
        return SKIP, ""
    if statuses != {"success"}:
        return UNKNOWN, "알 수 없는 결과 표시"
    kinds = {name for name, _ in method.annotations} & TEST_ANNOTATIONS
    indexes = [index for _, index in results]
    if kinds == {"Test"}:
        return (PASS, "") if indexes == [None] else (UNKNOWN, "결과가 한 건이 아닙니다")
    if not kinds <= {"ParameterizedTest", "RepeatedTest"} or None in indexes or len(set(indexes)) != len(indexes):
        return UNKNOWN, "결과를 회차에 연결할 수 없습니다"
    expected = invocation_count(method, sources)
    if expected is None:
        return UNKNOWN, f"실행 횟수를 소스에서 셀 수 없습니다, 결과 {len(indexes)}건"
    required = set(range(1, expected + 1))
    if set(indexes) == required:
        return PASS, ""
    if set(indexes) < required:
        return PARTIAL, f"{len(indexes)}/{expected}회"
    return UNKNOWN, f"소스는 {expected}회인데 결과는 {len(indexes)}건입니다"


def link(found, names):
    linked, unlinked = defaultdict(list), []
    for _, status, path in found:
        match = PATH.match(path)
        if match and match.group(1) in names:
            linked[match.group(1)].append((status, int(match.group(3)) if match.group(3) else None))
        else:
            unlinked.append(path)
    return linked, unlinked


def judge_class(declared, wanted, sources, xml, html):
    methods = all_methods(declared, sources.classes)
    selected = [m for m in methods if wanted is None or m.name in wanted]
    absent = sorted((wanted or set()) - {m.name for m in methods})
    problems = [f"{declared.name}#{name}: 목록의 메서드가 소스에 없습니다" for name in absent]
    if not selected and not problems:
        problems.append(f"{declared.name}: 시험 메서드를 찾지 못했습니다")
    if declared.nested:
        problems.append(f"{declared.name}: @Nested 시험은 판정하지 못합니다")
    found = html.get(declared.fqcn, [])
    if Counter(xml.get(declared.fqcn, [])) != Counter((name, status) for name, status, _ in found):
        return [Verdict(declared.name, m.name, UNKNOWN, "HTML 과 XML 결과가 다릅니다") for m in selected], problems
    linked, unlinked = link(found, {m.name for m in methods})
    problems += [f"{declared.name}: 소스의 메서드에 연결할 수 없는 결과 {path}" for path in unlinked]
    repeated = {name for name, count in Counter(m.name for m in methods).items() if count > 1}
    verdicts = []
    for method in selected:
        results = linked.get(method.name, [])
        if method.name in repeated:
            status, note = UNKNOWN, "같은 이름의 메서드가 여러 개입니다"
        else:
            status, note = judge_method(method, results, sources)
        verdicts.append(Verdict(declared.name, method.name, status, note, [s for s, _ in results]))
    return verdicts, problems


def read_lists(paths):
    wanted = {}
    for path in paths:
        with open(path, encoding="utf-8") as handle:
            for line in filter(None, (raw.strip() for raw in handle)):
                name, _, method = line.partition("#")
                if not method:
                    wanted[name] = None
                elif wanted.get(name, set()) is not None:
                    wanted.setdefault(name, set()).add(method)
    if not wanted:
        raise InputError("판정 목록이 비었습니다")
    return wanted


def check(report_path, list_paths, repo, commit=None):
    wanted = read_lists(list_paths)
    sources = Sources(read_sources(repo, commit))
    report = Report(report_path)
    xml, html = xml_results(report), html_results(report)
    if not xml or not html:
        raise InputError("보고서에 test-results 의 XML 과 reports 의 HTML 이 모두 있어야 합니다")
    verdicts, problems = [], []
    for name, methods in wanted.items():
        found = sources.classes.get(name, [])
        if len(found) != 1:
            reason = "찾지 못했습니다" if not found else "하나로 정하지 못했습니다"
            problems.append(f"{name}: 소스에서 클래스를 {reason}")
            continue
        judged, raised = judge_class(found[0], methods, sources, xml, html)
        verdicts += judged
        problems += raised
    return wanted, verdicts, problems


def passed(verdicts, problems):
    return bool(verdicts) and not problems and all(v.status == PASS for v in verdicts)


def class_state(verdicts):
    statuses = {v.status for v in verdicts}
    if statuses == {PASS}:
        return "전부 통과"
    return "결과 없음" if statuses == {NOT_RUN} else "일부만 통과 또는 문제 있음"


def render_status(status, by_class):
    lines = []
    for owner in sorted(by_class):
        hit = [v for v in by_class[owner] if v.status == status]
        if not hit:
            continue
        if status == NOT_RUN and len(hit) == len(by_class[owner]):
            lines.append(f"  {owner}: 대상 메서드 {len(hit)}개 전부")
        else:
            names = ", ".join(v.method + (f" ({v.note})" if v.note else "") for v in hit)
            lines.append(f"  {owner}: {names}")
    return [f"[{status}]", *lines] if lines else []


def render(wanted, verdicts, problems):
    counts = Counter(v.status for v in verdicts)
    results = Counter(s for v in verdicts for s in v.results)
    by_class = defaultdict(list)
    for verdict in verdicts:
        by_class[verdict.owner].append(verdict)
    states = Counter(class_state(group) for group in by_class.values())
    lines = [
        f"대상: 클래스 {len(wanted)}개, 시험 메서드 {len(verdicts)}개",
        "메서드 판정: " + " · ".join(f"{s} {counts[s]}" for s in STATUSES),
        f"연결한 결과: 통과 {results['success']}건 · 실패 {results['failures']}건 · 건너뜀 {results['skipped']}건",
        "클래스: " + " · ".join(f"{state} {count}" for state, count in sorted(states.items())),
    ]
    for status in STATUSES[1:]:
        lines += render_status(status, by_class)
    if problems:
        lines += ["[목록·연결 문제]", *(f"  {problem}" for problem in problems)]
    lines.append("판정: 전체 통과" if passed(verdicts, problems) else "판정: 전체 통과 아님")
    return lines


def describe_source(repo, commit):
    def git(*args):
        done = subprocess.run(["git", "-C", repo, *args], capture_output=True, text=True, encoding="utf-8")
        return done.stdout.strip()

    if commit:
        return f"커밋 {git('rev-parse', '--short', commit)}"
    dirty = "수정한 파일 있음" if git("status", "--porcelain", "--", *SOURCE_ROOTS) else "수정 없음"
    return f"작업 폴더, HEAD {git('rev-parse', '--short', 'HEAD')}, {dirty}"


def main(argv=None):
    parser = argparse.ArgumentParser(description="CI 시험 보고서로 인증·인가 시험의 실행 결과를 판정합니다.")
    parser.add_argument("report", help="backend-test-report zip 또는 backend/build 폴더")
    parser.add_argument("--list", action="append", dest="lists", help="판정 목록 파일, 여러 번 지정할 수 있습니다")
    parser.add_argument("--commit", help="보고서를 만든 커밋, 없으면 작업 폴더의 소스를 읽습니다")
    args = parser.parse_args(argv)
    lists = args.lists or [os.path.join(HERE, name) for name in DEFAULT_LISTS]
    try:
        outcome = check(args.report, lists, REPO, args.commit)
    except (InputError, OSError, ET.ParseError, zipfile.BadZipFile, UnicodeDecodeError) as error:
        print(f"판정할 수 없습니다: {error}", file=sys.stderr)
        return 2
    print(f"소스: {describe_source(REPO, args.commit)}")
    print("\n".join(render(*outcome)))
    return 0 if passed(outcome[1], outcome[2]) else 1


if __name__ == "__main__":
    for stream in (sys.stdout, sys.stderr):
        stream.reconfigure(encoding="utf-8")
    sys.exit(main())
