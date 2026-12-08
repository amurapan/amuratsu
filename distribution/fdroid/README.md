# Publishing the Amuratsu F-Droid channel

The developer repository is served at <https://amurapan.github.io/amuratsu/fdroid/repo>. Android signs the application and F-Droid signs the repository index with separate keys. Keep the F-Droid working directory, its private keystore and its configuration backed up together outside the checkout. Existing subscribers trust that key.

For each Android release:

1. In the existing private F-Droid working directory, set `repo_url` to the URL above, `repo_name` to `Amuratsu`, `repo_icon` to the project icon and `archive_older` to zero. Sync the adjacent application metadata file into `metadata/`. Copy `short_description.txt` and `full_description.txt` from the checkout’s `metadata/en-US/` and `metadata/ru/` into the corresponding `metadata/io.github.amurapan.amuratsu/<locale>/` directories. Keep a single APK in `repo/`, the signed universal release named `io.github.amurapan.amuratsu_VERSIONCODE.apk`. Older releases remain on GitHub.
2. Run `fdroid update` there. Check the new version and certificate in the generated index. From the checkout run `python3 distribution/fdroid/channel.py bundle /path/to/private-working-dir/repo Amuratsu-VERSION-fdroid-index.zip`. The ZIP contains the public index, metadata and icons. The command prints its SHA-256.
3. Attach that ZIP and the unchanged `Amuratsu-VERSION-universal-release.apk` to the GitHub release. Publish it, then update `channel.json` with the release tag and the printed digest. Push the change to main. Pages checks both downloads and deploys the indexed version. Updating documentation between releases preserves the channel.
4. Open the repository with the fingerprint in the main README and refresh it in F-Droid. Check the version and install or update an existing release.
