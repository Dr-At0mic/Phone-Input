# Signing the Windows installers

Unsigned installers make Windows show "Windows protected your PC". The release workflow
(`.github/workflows/build.yml`, Windows job) signs the `.msi` and `.exe` as soon as one of these is set
up in the repository's **Settings › Secrets and variables › Actions**. Until then, signing is skipped
and releases work as before. The Microsoft Store package is signed by Partner Center, not here.

## Option 1: SignPath Foundation (free for open-source projects)

1. Apply at https://signpath.org (the project must be open source and have a public release history).
2. In SignPath, create a project with slug `phone-input`, a signing policy `release-signing`, and an
   artifact configuration that signs `*.msi` and `*.exe` inside the uploaded zip.
3. Link the GitHub repository as a trusted build system, then add the secrets
   `SIGNPATH_API_TOKEN` (a CI user's API token) and `SIGNPATH_ORGANIZATION_ID`.

## Option 2: your own code signing certificate

Export it as a `.pfx` file, then add the secrets `WINDOWS_CERT_PFX_BASE64` (the file, base64-encoded:
`[Convert]::ToBase64String([IO.File]::ReadAllBytes("cert.pfx"))` in PowerShell) and
`WINDOWS_CERT_PASSWORD`. Certificates kept on a hardware token or in a cloud signing service can't be
exported this way; use their own signing tools instead.

Windows SmartScreen also builds trust per certificate over time, so the warning can still appear for a
while after the first signed release.
