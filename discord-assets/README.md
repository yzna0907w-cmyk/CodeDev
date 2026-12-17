# CodeDev Discord Rich Presence artwork

The release pipeline prefers the generated transparent PNG pack at `source-png/`. The pack contains 24 individual **512 × 512 RGBA PNGs**: the Y7Z/CodeDev badge and 23 distinct language/framework marks. The SVGs remain as a fallback source only.

## Asset keys

- `codedev` — Y7Z/CodeDev badge.
- `lang_<language>` — large activity image for the active language.
- `lang_react`, `lang_nodejs`, `lang_nextjs`, and `lang_threejs` — framework artwork. React, Next.js, and Three.js are selected automatically when detected in a project `package.json`.

The app sends `codedev` as the small overlay while a language/framework is active. When no language is active, CodeDev artwork appears by itself.

## Build flow

Upload `CodeDev_Artwork_Pack.zip` to `artwork/CodeDev_Artwork_Pack.zip` in the main repository. CI validates the PNG dimensions and alpha channel, installs the launcher foreground image, exports the Discord artwork, and publishes the PNGs to the `discord-assets` branch. Discord receives HTTPS PNG URLs from that branch.

The SVG files are not used when the generated PNG pack is present.
