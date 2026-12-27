"""Verify real AGP JaCoCo report output before publishing coverage artifacts."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET


def check_report(directory):
    directory = Path(directory)
    if not (directory / 'index.html').is_file():
        raise ValueError('Missing HTML coverage report')
    report = ET.parse(directory / 'report.xml').getroot()
    if report.tag != 'report':
        raise ValueError('Expected a JaCoCo XML report')
    total = report.find("counter[@type='LINE']")
    if total is None or int(total.attrib['covered']) <= 0:
        raise ValueError('No covered lines reported')
    for name in ('VerifiedOfferQuotes.java', 'CatalogPresentation.kt'):
        source = report.find(f"package[@name='com/example']/sourcefile[@name='{name}']")
        counter = None if source is None else source.find("counter[@type='LINE']")
        if counter is None or int(counter.attrib['covered']) <= 0:
            raise ValueError(f'No covered lines for {name}')
    covered, missed = int(total.attrib['covered']), int(total.attrib['missed'])
    print(f'App JVM line coverage: {covered}/{covered + missed} ({100 * covered / (covered + missed):.2f}%)')


if __name__ == '__main__':
    check_report(sys.argv[1])
