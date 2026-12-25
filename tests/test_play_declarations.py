from __future__ import annotations

import csv
import importlib.util
import json
from pathlib import Path

import pytest

_spec = importlib.util.spec_from_file_location(
    "play_declarations",
    Path(__file__).parents[1] / "scripts/play_declarations.py",
)
assert _spec and _spec.loader
play = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(play)

MANIFEST = """<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <uses-permission android:name="android.permission.INTERNET" />
    <application />
</manifest>
"""
GRADLE = """dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("com.example:ads:1.0")
    // implementation("com.example:disabled:1.0")
}
"""
USAGE = "PSL_DATA_USAGE_RESPONSES:PSL_DEVICE_ID:"
ANSWERS = {
    ("PSL_DATA_COLLECTION_COLLECTS_PERSONAL_DATA", ""): "TRUE",
    ("PSL_DATA_COLLECTION_ENCRYPTED_IN_TRANSIT", ""): "TRUE",
    ("PSL_DATA_TYPES_IDENTIFIERS", "PSL_DEVICE_ID"): "TRUE",
    ("PSL_DATA_TYPES_LOCATION", "PSL_PRECISE_LOCATION"): "",
    (
        f"{USAGE}PSL_DATA_USAGE_COLLECTION_AND_SHARING",
        "PSL_DATA_USAGE_ONLY_COLLECTED",
    ): "TRUE",
    (
        f"{USAGE}PSL_DATA_USAGE_COLLECTION_AND_SHARING",
        "PSL_DATA_USAGE_ONLY_SHARED",
    ): "TRUE",
    (f"{USAGE}PSL_DATA_USAGE_EPHEMERAL", ""): "FALSE",
    (
        f"{USAGE}DATA_USAGE_USER_CONTROL",
        "PSL_DATA_USAGE_USER_CONTROL_REQUIRED",
    ): "TRUE",
    (f"{USAGE}DATA_USAGE_COLLECTION_PURPOSE", "PSL_ADVERTISING"): "TRUE",
    (f"{USAGE}DATA_USAGE_SHARING_PURPOSE", "PSL_ADVERTISING"): "TRUE",
}


@pytest.fixture
def repo(tmp_path: Path) -> Path:
    main = tmp_path / "android/app/src/main"
    main.mkdir(parents=True)
    (main / "AndroidManifest.xml").write_text(MANIFEST)
    (tmp_path / "android/app/build.gradle.kts").write_text(GRADLE)
    (tmp_path / "android/play").mkdir()
    (tmp_path / "android/play/declarations.json").write_text(
        json.dumps(
            {
                "permissions": ["android.permission.INTERNET"],
                "dependencies": ["com.example:ads"],
                "data_safety": {
                    "data_types": ["PSL_DEVICE_ID"],
                    "purposes": ["PSL_ADVERTISING"],
                },
            }
        )
    )
    return tmp_path


def write_csv(repo: Path, answers: dict[tuple[str, str], str]) -> None:
    path = repo / "android/play/data_safety.csv"
    with path.open("w", newline="") as handle:
        writer = csv.writer(handle)
        writer.writerow([play.QUESTION, play.RESPONSE, play.VALUE])
        writer.writerows([*key, value] for key, value in answers.items())


def test_matching_declarations_pass(repo: Path) -> None:
    write_csv(repo, ANSWERS)
    assert play.main(["check", "--require-csv"], repo) == 0


def test_missing_csv_only_fails_when_required(
    repo: Path, capsys: pytest.CaptureFixture[str]
) -> None:
    assert play.main(["check"], repo) == 0
    assert "data_safety.csv is missing" in capsys.readouterr().out
    assert play.main(["check", "--require-csv"], repo) == 1


def test_new_library_and_permission_fail_until_accepted(repo: Path) -> None:
    gradle = repo / "android/app/build.gradle.kts"
    gradle.write_text(GRADLE.replace("// implementation", "implementation"))
    manifest = repo / "android/app/src/main/AndroidManifest.xml"
    manifest.write_text(MANIFEST.replace("INTERNET", "CAMERA"))

    errors, _ = play.check(repo)
    assert errors == [
        "Permissions: android.permission.CAMERA was added without review",
        "Permissions: android.permission.INTERNET was removed without review",
        "Libraries: com.example:disabled was added without review",
    ]

    assert play.main(["accept"], repo) == 0
    assert play.check(repo)[0] == []


def test_permission_added_by_sdk_fails_until_accepted(repo: Path) -> None:
    merged = repo / "merged.xml"
    added = "".join(
        f'<uses-permission android:name="{name}" />'
        for name in (
            "app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
            "com.google.android.gms.permission.AD_ID",
        )
    )
    merged.write_text(MANIFEST.replace("<application />", added))
    path = repo / "android/play/declarations.json"
    reviewed = json.loads(path.read_text())
    reviewed["merged_permissions"] = ["android.permission.INTERNET"]
    path.write_text(json.dumps(reviewed))

    errors, _ = play.check(repo, merged_manifest=merged)
    assert errors == [
        "Permissions including SDKs: com.google.android.gms.permission.AD_ID "
        "was added without review"
    ]
    assert play.main(["accept", "--merged-manifest", str(merged)], repo) == 0
    assert play.main(["check", "--merged-manifest", str(merged)], repo) == 0


def test_missing_merged_manifest_fails(repo: Path) -> None:
    missing = str(repo / "missing.xml")
    assert play.main(["check", "--merged-manifest", missing], repo) == 1


def test_version_bump_needs_no_review(repo: Path) -> None:
    gradle = repo / "android/app/build.gradle.kts"
    gradle.write_text(GRADLE.replace("ads:1.0", "ads:2.0"))
    assert play.check(repo)[0] == []


def test_unreadable_dependency_fails(repo: Path) -> None:
    gradle = repo / "android/app/build.gradle.kts"
    gradle.write_text("dependencies {\n    implementation(libs.ads)\n}\n")
    assert play.main(["check"], repo) == 1


@pytest.mark.parametrize(
    ("key", "value"),
    [
        (("PSL_DATA_TYPES_IDENTIFIERS", "PSL_DEVICE_ID"), ""),
        (("PSL_DATA_TYPES_LOCATION", "PSL_PRECISE_LOCATION"), "TRUE"),
        (("PSL_DATA_COLLECTION_ENCRYPTED_IN_TRANSIT", ""), "FALSE"),
        ((f"{USAGE}PSL_DATA_USAGE_EPHEMERAL", ""), "TRUE"),
        ((f"{USAGE}DATA_USAGE_SHARING_PURPOSE", "PSL_ADVERTISING"), ""),
    ],
)
def test_wrong_answer_fails(repo: Path, key: tuple[str, str], value: str) -> None:
    write_csv(repo, {**ANSWERS, key: value})
    assert len(play.check(repo)[0]) == 1


def test_other_csv_is_rejected(repo: Path) -> None:
    (repo / "android/play/data_safety.csv").write_text("a,b\n1,2\n")
    assert play.main(["check"], repo) == 1


def test_collected_only_type_must_not_be_shared(repo: Path) -> None:
    path = repo / "android/play/declarations.json"
    reviewed = json.loads(path.read_text("utf-8"))
    reviewed["data_safety"]["collected_only"] = {
        "PSL_PRECISE_LOCATION": {
            "purposes": ["PSL_APP_FUNCTIONALITY"],
            "optional": True,
        }
    }
    path.write_text(json.dumps(reviewed), "utf-8")
    usage = "PSL_DATA_USAGE_RESPONSES:PSL_PRECISE_LOCATION:"
    sharing = f"{usage}PSL_DATA_USAGE_COLLECTION_AND_SHARING"
    answers = {
        **ANSWERS,
        ("PSL_DATA_TYPES_LOCATION", "PSL_PRECISE_LOCATION"): "TRUE",
        (sharing, "PSL_DATA_USAGE_ONLY_COLLECTED"): "TRUE",
        (f"{usage}PSL_DATA_USAGE_EPHEMERAL", ""): "FALSE",
        (
            f"{usage}DATA_USAGE_USER_CONTROL",
            "PSL_DATA_USAGE_USER_CONTROL_OPTIONAL",
        ): "TRUE",
        (f"{usage}DATA_USAGE_COLLECTION_PURPOSE", "PSL_APP_FUNCTIONALITY"): "TRUE",
    }
    write_csv(repo, answers)
    assert play.check(repo)[0] == []

    write_csv(repo, {**answers, (sharing, "PSL_DATA_USAGE_ONLY_SHARED"): "TRUE"})
    assert len(play.check(repo)[0]) == 1
