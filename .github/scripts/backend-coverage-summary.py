"""Print the backend JaCoCo coverage as a short Markdown report, for the GitHub job summary and the PR comment.

Usage: python3 backend-coverage-summary.py <jacoco.xml> [changed-files.txt]
The optional file lists the pull request's changed files, one repository path per line. Of those, only the
ones below the minimum are named, so the report stays short however large the pull request is.
The minimum only marks rows; the build itself is failed by jacoco:check in backend/pom.xml.
"""
import sys
import xml.etree.ElementTree as ElementTree
from pathlib import Path

ROOT_PACKAGE = 'io/github/cellul4r/max_flow_racer'
SOURCE_FOLDER = 'backend/src/main/java'
MINIMUM = 0.80
MOST_FILES_NAMED = 10


def read_files(report):
    """Every source file of the report: its repository path -> {'LINE': (missed, covered), 'BRANCH': ...}."""
    files = {}
    for package in ElementTree.parse(report).getroot().iter('package'):
        for source in package.findall('sourcefile'):
            files[f'{SOURCE_FOLDER}/{package.get("name")}/{source.get("name")}'] = {
                counter.get('type'): (int(counter.get('missed')), int(counter.get('covered')))
                for counter in source.findall('counter')
            }
    return files


def missed(counters, kind):
    return sum(file.get(kind, (0, 0))[0] for file in counters)


def ratio(counters, kind):
    """The covered share, or None when there is nothing to cover (a file without branches, for example)."""
    covered = sum(file.get(kind, (0, 0))[1] for file in counters)
    total = missed(counters, kind) + covered
    return covered / total if total else None


def below_minimum(value):
    return value is not None and value < MINIMUM


def percent(value):
    # Rounded down, so 79.96% is never shown as a failing "80.0%".
    return '–' if value is None else f'{int(value * 1000) / 10}%'


def marked(value):
    return percent(value) if value is None else f'{"❌" if below_minimum(value) else "✅"} {percent(value)}'


def module(path):
    rest = path.removeprefix(f'{SOURCE_FOLDER}/{ROOT_PACKAGE}/')
    return rest.split('/')[0] if '/' in rest else '(application)'


def print_table(first_column, rows, show=percent):
    print(f'| {first_column} | Lines | Branches |')
    print('| --- | ---: | ---: |')
    for name, counters in rows:
        print(f'| {name} | {show(ratio(counters, "LINE"))} | {show(ratio(counters, "BRANCH"))} |')


def print_weak_files(changed):
    weak = [path for path, file in changed.items()
            if below_minimum(ratio([file], 'LINE')) or below_minimum(ratio([file], 'BRANCH'))]
    if not weak:
        print(f'\nEvery changed file is at {MINIMUM:.0%} or more.')
        return
    # The files with the most untested code come first.
    weak.sort(key=lambda path: (-missed([changed[path]], 'LINE') - missed([changed[path]], 'BRANCH'), path))
    print(f'\n**Changed files below {MINIMUM:.0%}: {len(weak)}**\n')
    print_table('File', [(f'`{Path(path).name}`', [changed[path]]) for path in weak[:MOST_FILES_NAMED]])
    if len(weak) > MOST_FILES_NAMED:
        print(f'\n…and {len(weak) - MOST_FILES_NAMED} more, with less untested code.')


def main():
    report = Path(sys.argv[1])
    print('### Backend coverage\n')
    if not report.exists():
        print('No coverage report was produced: the build stopped before the tests finished. '
              'See the "Run tests and check coverage" step.')
        return
    files = read_files(report)
    changed_paths = Path(sys.argv[2]).read_text().splitlines() if len(sys.argv) > 2 else []
    changed = {path: files[path] for path in changed_paths if path in files}

    rows = [('**Whole backend**', files.values())]
    if changed:
        rows.append((f'Changed files ({len(changed)})', changed.values()))
    print_table(f'At least {MINIMUM:.0%} needed', rows, show=marked)
    if changed:
        print_weak_files(changed)

    print('\n<details><summary>By module</summary>\n')
    print_table('Module', [(name, [file for path, file in files.items() if module(path) == name])
                           for name in sorted({module(path) for path in files})])
    print('\n</details>')


if __name__ == '__main__':
    main()
