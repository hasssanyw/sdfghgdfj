# DNSonic

DNSonic is a standalone DNS server tester and changer, extracted from the DNS section of the original WIFI Analyst project and adapted for Android TV / Google TV.

## Features
- Turkish, Syrian and global DNS server groups retained from the source project.
- Real DNS query latency tests over UDP/53, individual server selection and batch testing.
- Optional current-network DNS entry and custom IPv4 DNS entries.
- DNS connection through Android VpnService, including connect/disconnect state.
- DNS trust inspection using PTR and RDAP data.
- Arabic and English interface, dark/light themes, and saved preferences.
- TV-first landscape layout with a matte, low-glare visual design, large readable controls, clear focus states, and D-pad / OK remote navigation.

## TV interface redesign
- Removed blur, glow, animated ambient effects, and translucent Liquid Glass surfaces.
- Replaced them with opaque matte panels, restrained warm accent color, and clear contrast.
- Enlarged remote-friendly controls and made focused elements visually obvious.
- Preserved the existing DNS testing, selection, VPN, trust-check, language, and theme logic.

## Build APK with GitHub Actions
1. Create a GitHub repository and upload the contents of this folder (not the folder wrapper).
2. Open **Actions → Build DNSonic APK → Run workflow** (or push to `main`).
3. Download the **DNSonic-APK** artifact from the completed workflow.

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Notes
- DNS tests require an internet connection and servers that answer direct UDP/53 queries.
- Connecting a DNS server creates a local Android VPN profile; Android displays its standard VPN permission prompt.
- The current DNS option reads the active Android network's IPv4 DNS server when available.
- Android TV devices vary in support for VPN services and remote keyboard input.
