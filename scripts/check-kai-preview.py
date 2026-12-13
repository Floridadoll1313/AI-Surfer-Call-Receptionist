import pathlib
import xml.etree.ElementTree as ET
ns = '{http://schemas.android.com/apk/res/android}'
paths = [p for p in pathlib.Path('preview/build/intermediates').glob('**/AndroidManifest.xml') if 'merged_manifest' in str(p) or 'packaged_manifest' in str(p)]
assert paths, 'No merged manifest'
for p in paths:
    root = ET.parse(p).getroot()
    assert root.get('package') == 'com.aistudio.oceansurfer.kxmvqp.preview', p
    assert not any(x.tag.startswith('uses-permission') for x in root), p
    app = root.find('application')
    assert app.get(ns+'allowBackup') == 'false'
    assert app.get(ns+'name') in (None, 'android.app.Application')
    assert not any(app.findall(t) for t in ('service','receiver','provider','activity-alias'))
    assert [a.get(ns+'name') for a in app.findall('activity')] == ['com.example.preview.PreviewActivity']
print('Standalone Preview manifest isolation passed')
