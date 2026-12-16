"""Fail-closed isolation checks for the generated offline Preview manifests."""
from pathlib import Path
import xml.etree.ElementTree as ET

NS = "{http://schemas.android.com/apk/res/android}"
PACKAGE = "com.aistudio.oceansurfer.kxmvqp.preview"
ACTIVITY = "com.example.preview.PreviewActivity"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def validate_manifest(xml_text):
    # Gradle produces UTF-8 XML. Reject DTDs and entity declarations before parsing.
    require("<!DOCTYPE" not in xml_text and "<!ENTITY" not in xml_text,
            "DTD or entity declaration is forbidden")
    root = ET.fromstring(xml_text)
    require(root.tag == "manifest" and root.get("package") == PACKAGE,
            "Unexpected Preview package")
    require(root.get(NS + "sharedUserId") is None, "Shared user ID is forbidden")
    require(not any(element.tag.startswith("uses-permission") for element in root),
            "Preview must request no permissions")
    apps = root.findall("application")
    require(len(apps) == 1, "Expected exactly one application")
    app = apps[0]
    require(app.get(NS + "allowBackup") == "false", "Backup must be disabled")
    require(app.get(NS + "usesCleartextTraffic") == "false",
            "Cleartext traffic must be explicitly disabled")
    require(app.get(NS + "name") in (None, "android.app.Application"),
            "Unexpected application class")
    require(not any(app.findall(tag) for tag in
                    ("service", "receiver", "provider", "activity-alias")),
            "Unexpected background or exported component")
    activities = app.findall("activity")
    require([activity.get(NS + "name") for activity in activities] == [ACTIVITY],
            "Unexpected activity")
    require(activities[0].get(NS + "exported") == "true",
            "Expected the single launcher activity")


def main():
    paths = [path for path in Path("preview/build/intermediates").glob("**/AndroidManifest.xml")
             if "merged_manifest" in str(path) or "packaged_manifest" in str(path)]
    require(bool(paths), "No generated Preview manifest found")
    for path in paths:
        try:
            validate_manifest(path.read_text(encoding="utf-8"))
        except (ValueError, ET.ParseError) as error:
            raise SystemExit(f"{path}: {error}") from error
    print(f"Standalone Preview manifest isolation passed ({len(paths)} manifests)")


if __name__ == "__main__":
    main()
