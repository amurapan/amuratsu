"""Package a locally signed F-Droid index, or stage it with its public APK for Pages."""

import argparse
import hashlib
import json
import shutil
import zipfile
from pathlib import Path

APP = "io.github.amurapan.amuratsu"
REPO = "https://amurapan.github.io/amuratsu/fdroid/repo"
APK_SIGNER = "760433ea58d692ec5beab576857b485af53ccff953312ff1c12ef80ac7c6d9d1"


def digest(path):
    with path.open("rb") as src:
        return hashlib.file_digest(src, "sha256").hexdigest()


def apk_record(index):
    if index["repo"]["address"] != REPO or set(index["packages"]) != {APP}:
        raise ValueError("Unexpected repository address or application")
    # The earlier APKs stay available on GitHub Releases.
    versions = list(index["packages"][APP]["versions"].values())
    if len(versions) != 1:
        raise ValueError("Index one universal APK per release")
    version = versions[0]
    manifest = version["manifest"]
    if manifest["signer"]["sha256"] != [APK_SIGNER]:
        raise ValueError("APK certificate differs from the Amuratsu release certificate")
    name = f"{APP}_{int(manifest['versionCode'])}.apk"
    if version["file"]["name"] != "/" + name:
        raise ValueError("Unexpected APK filename")
    return name, version["file"], manifest["versionName"]


def bundle(repo, output):
    index = json.loads((repo / "index-v2.json").read_bytes())
    name, record, _ = apk_record(index)
    if digest(repo / name) != record["sha256"]:
        raise ValueError("APK does not match the signed repository")
    for required in ("entry.jar", "index-v1.jar", "index.jar", "index.png"):
        if not (repo / required).is_file():
            raise ValueError(f"Missing {required}")
    with zipfile.ZipFile(output, "x", compression=zipfile.ZIP_DEFLATED) as archive:
        for path in sorted(repo.rglob("*")):
            rel = path.relative_to(repo)
            if path.is_file() and path.suffix != ".apk" and rel.parts[0] != "status":
                archive.write(path, rel)
    print(digest(output))


def stage(bundle_file, apk, target, channel):
    if digest(bundle_file) != channel["indexSha256"]:
        raise ValueError("Index bundle checksum differs from channel.json")
    with zipfile.ZipFile(bundle_file) as archive:
        index = json.loads(archive.read("index-v2.json"))
        name, record, version = apk_record(index)
        if channel["tag"] != f"v{version}":
            raise ValueError("APK version differs from the release tag")
        if apk.stat().st_size != record["size"] or digest(apk) != record["sha256"]:
            raise ValueError("Downloaded APK differs from the signed index")
        target.mkdir(parents=True, exist_ok=False)
        archive.extractall(target)
    shutil.copyfile(apk, target / name)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    pack = commands.add_parser("bundle")
    pack.add_argument("repo", type=Path)
    pack.add_argument("output", type=Path)
    deploy = commands.add_parser("stage")
    deploy.add_argument("bundle", type=Path)
    deploy.add_argument("apk", type=Path)
    deploy.add_argument("target", type=Path)
    args = parser.parse_args()
    if args.command == "bundle":
        bundle(args.repo, args.output)
    else:
        channel = json.loads(Path(__file__).with_name("channel.json").read_bytes())
        stage(args.bundle, args.apk, args.target, channel)
