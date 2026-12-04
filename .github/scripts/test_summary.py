import glob
import os
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict

PREFIX = "com.sleekydz86.idolglow."


def area_of(suite_name):
    name = suite_name[len(PREFIX):] if suite_name.startswith(PREFIX) else suite_name
    return name.split(".")[0]


def collect(results_dir):
    totals = defaultdict(lambda: [0, 0, 0, 0, 0])
    failed = []
    for path in sorted(glob.glob(os.path.join(results_dir, "*.xml"))):
        suite = ET.parse(path).getroot()
        first = suite.find("testcase")
        class_name = first.get("classname", "") if first is not None else suite.get("name", "")
        row = totals[area_of(class_name)]
        row[0] += 1
        row[1] += int(suite.get("tests", 0))
        row[2] += int(suite.get("failures", 0)) + int(suite.get("errors", 0))
        row[3] += int(suite.get("skipped", 0))
        row[4] += float(suite.get("time", 0))
        for case in suite.iter("testcase"):
            if case.find("failure") is not None or case.find("error") is not None:
                failed.append(f"{case.get('classname')} > {case.get('name')}")
    return totals, failed


def render(totals, failed, title):
    classes = sum(r[0] for r in totals.values())
    tests = sum(r[1] for r in totals.values())
    fails = sum(r[2] for r in totals.values())
    skipped = sum(r[3] for r in totals.values())
    lines = [
        f"## {title}",
        "",
        f"- 클래스 {classes}개, 테스트 {tests}개, 통과 {tests - fails - skipped}개, 실패 {fails}개, 건너뜀 {skipped}개",
        "",
        "| 영역 | 클래스 | 테스트 | 실패 | 건너뜀 | 시간(초) |",
        "| --- | ---: | ---: | ---: | ---: | ---: |",
    ]
    for area in sorted(totals):
        c, t, f, s, sec = totals[area]
        lines.append(f"| {area} | {c} | {t} | {f} | {s} | {sec:.0f} |")
    if failed:
        lines += ["", "### 실패한 테스트", ""] + [f"- {name}" for name in failed]
    return "\n".join(lines) + "\n"


def main():
    results_dir = sys.argv[1]
    title = sys.argv[2] if len(sys.argv) > 2 else "백엔드 테스트 결과"
    totals, failed = collect(results_dir)
    if not totals:
        print(f"## {title}\n\n테스트 결과 파일이 없습니다. 테스트 전에 빌드가 멈췄는지 확인하세요.")
        return
    print(render(totals, failed, title))


if __name__ == "__main__":
    main()
