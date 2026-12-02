"""Print the backend JaCoCo coverage as a Markdown table for the GitHub job summary.

Usage: python3 backend-coverage-summary.py <jacoco.csv> [minimum]
The minimum (default 0.80) only marks rows; the build itself is failed by jacoco:check.
"""
import csv
import sys
from pathlib import Path

ROOT_PACKAGE = 'io.github.cellul4r.max_flow_racer'
COUNTERS = (('LINE', 'Lines'), ('BRANCH', 'Branches'), ('INSTRUCTION', 'Instructions'))


def ratio(rows, counter):
    missed = sum(int(row[f'{counter}_MISSED']) for row in rows)
    covered = sum(int(row[f'{counter}_COVERED']) for row in rows)
    total = missed + covered
    return covered / total if total else 1.0


def module(package):
    rest = package.removeprefix(ROOT_PACKAGE).lstrip('.')
    return rest.split('.')[0] if rest else '(application)'


def main():
    report = Path(sys.argv[1])
    minimum = float(sys.argv[2]) if len(sys.argv) > 2 else 0.80
    print('## Backend coverage\n')
    if not report.exists():
        print('No coverage report was produced: the build stopped before the tests finished. '
              'See the "Run tests and check coverage" step.')
        return
    rows = list(csv.DictReader(report.open()))

    print(f'Required: at least **{minimum:.0%}** of lines and of branches.\n')
    print('| Metric | Coverage | Status |')
    print('| --- | ---: | --- |')
    for counter, label in COUNTERS:
        value = ratio(rows, counter)
        enforced = counter in ('LINE', 'BRANCH')
        status = ('✅ pass' if value >= minimum else '❌ below minimum') if enforced else 'reported only'
        print(f'| {label} | {value:.1%} | {status} |')

    print('\n<details><summary>By module</summary>\n')
    print('| Module | Lines | Branches |')
    print('| --- | ---: | ---: |')
    for name in sorted({module(row['PACKAGE']) for row in rows}):
        part = [row for row in rows if module(row['PACKAGE']) == name]
        print(f'| {name} | {ratio(part, "LINE"):.1%} | {ratio(part, "BRANCH"):.1%} |')
    print('\n</details>')


if __name__ == '__main__':
    main()
