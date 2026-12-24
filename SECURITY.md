# Security and privacy

## Reporting a vulnerability

Please avoid posting credentials, cookies, or exploit details in a public issue. Use the repository's private vulnerability-reporting facility if it is enabled; otherwise contact the repository maintainer privately before publishing sensitive details.

## Data and network access

MediaSaver stores download history, queue items, settings, logs, and any cookies or tokens you choose to save on the device. Exported JSON backups can contain cookies and other sensitive information; protect them like passwords. Android automatic backup is disabled in the app manifest, but an exported backup is a separate file under your control.

The app contacts sites and services required by URLs you open or download, and may contact update and package repositories or services enabled by your settings. Requests to third-party sites are subject to those sites' policies. Private browsing and deletion behavior depend on the device and WebView; do not assume that a private session makes network activity anonymous.

## Permissions

The manifest declares network access, legacy and media storage permissions, and broad all-files access (`MANAGE_EXTERNAL_STORAGE`); the need for broad access is still being reviewed. It also declares notification, exact-alarm, battery-optimization exemption, and foreground-service permissions for download and scheduled-work features. The GitHub flavor additionally declares permission to request APK installs. Shizuku integration is optional and requires separate user authorization. Android version, flavor, and user choices determine which permissions are available or requested.

The app can download executable runtime packages and updates. Treat update sources and exported backups as sensitive. See [README](README.md) for current feature and verification status; physical-phone validation remains pending.
