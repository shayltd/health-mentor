# Samsung Health Data SDK

This folder is where `samsung-health-data-api-<version>.aar` goes.

The file is not in this repository and must not be, for two reasons: Samsung's
licence does not allow redistributing it, and this repository is public. It is
also not published to Maven, so the build cannot fetch it.

Two ways to supply it:

**For a local build.** Download the SDK zip from the Samsung Health Data SDK
page on developer.samsung.com, signed in with a Samsung account. Take
`samsung-health-data-api-<version>.aar` out of its `libs` folder and drop it
here. `.gitignore` keeps it out of git.

**For the GitHub Actions build.** Base64 the aar and store it as a repository
secret named `SAMSUNG_HEALTH_AAR_B64`:

    base64 -w0 samsung-health-data-api-1.1.0.aar > aar.txt

Then paste the contents into Settings, Secrets and variables, Actions, New
repository secret. A secret is not public. The workflow writes the file into
this folder before the build and the aar never enters the repository.

When the file is present the build defines `BuildConfig.SAMSUNG_SDK = true`
and links the SDK. When it is absent the build is unchanged and the app says
so on its diagnostics screen.
