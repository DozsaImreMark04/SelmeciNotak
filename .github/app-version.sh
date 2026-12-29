# Prints the app version as a step output. For a release, the tag has to match it: the updater compares
# the tag with the version inside the app, so a mismatch would offer the same update forever.
version=$(sed -n 's/^appVersionName = "\(.*\)"/\1/p' gradle/libs.versions.toml)
if [ "$GITHUB_EVENT_NAME" = release ] && [ "$GITHUB_REF_NAME" != "v$version" ]; then
    echo "::error::Tag $GITHUB_REF_NAME, but gradle/libs.versions.toml says $version" >&2
    exit 1
fi
echo "version=$version"
