"""Synthetic isolation regressions: no phone or Firebase access."""
import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location(
    "check_kai_preview", Path(__file__).with_name("check-kai-preview.py"))
checker = importlib.util.module_from_spec(spec)
spec.loader.exec_module(checker)

VALID = """<manifest xmlns:android="http://schemas.android.com/apk/res/android"
 package="com.aistudio.oceansurfer.kxmvqp.preview">
 <application android:allowBackup="false" android:usesCleartextTraffic="false">
 <activity android:name="com.example.preview.PreviewActivity" android:exported="true"/>
 </application></manifest>"""


class PreviewIsolationTests(unittest.TestCase):
    def test_valid(self):
        checker.validate_manifest(VALID)

    def test_reject_live_package(self):
        with self.assertRaises(ValueError):
            checker.validate_manifest(VALID.replace(".kxmvqp.preview", ".kxmvqp"))

    def test_reject_permissions(self):
        with self.assertRaises(ValueError):
            checker.validate_manifest(VALID.replace("<application", 
                '<uses-permission android:name="android.permission.INTERNET"/><application'))

    def test_reject_backup(self):
        with self.assertRaises(ValueError):
            checker.validate_manifest(VALID.replace('allowBackup="false"', 'allowBackup="true"'))

    def test_reject_cleartext_enabled(self):
        with self.assertRaisesRegex(ValueError, "Cleartext traffic"):
            checker.validate_manifest(VALID.replace('usesCleartextTraffic="false"',
                                                     'usesCleartextTraffic="true"'))

    def test_reject_cleartext_missing(self):
        with self.assertRaisesRegex(ValueError, "Cleartext traffic"):
            checker.validate_manifest(VALID.replace(' android:usesCleartextTraffic="false"', ''))

    def test_reject_provider(self):
        with self.assertRaises(ValueError):
            checker.validate_manifest(VALID.replace("</application>",
                '<provider android:name="Unexpected"/></application>'))

    def test_reject_dtd(self):
        with self.assertRaises(ValueError):
            checker.validate_manifest('<!DOCTYPE manifest [<!ENTITY extra "test">]>' + VALID)


if __name__ == "__main__":
    unittest.main()
