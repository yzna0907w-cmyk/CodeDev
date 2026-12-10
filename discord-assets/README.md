# Discord Rich Presence artwork

The SVG files are the editable source artwork. Discord's uploaded Rich Presence assets accept PNG, JPEG, and WebP; SVG files are not accepted.

The Android CI workflow exports every SVG to a **1024 × 1024 PNG** and publishes them in a separate artifact named **CodeDev-discord-art-assets**. Download and extract that artifact, then upload all PNG files in Discord Developer Portal → your CodeDev application → Rich Presence → Art Assets.

Keep the filenames as the asset keys (without the .png extension):
- `lang_<language>` is the large image while editing that language.
- `codedev` is the small overlay while a language is active.
- When idle, the app sends no custom image, so Discord uses the application's own icon.

The app cannot upload assets to Discord on your behalf. The one-time portal upload is required before the keys can resolve to images in a user's activity.
